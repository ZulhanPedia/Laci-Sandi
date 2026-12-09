package com.zulhanpedia.lacisandi.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.widget.RemoteViews
import com.zulhanpedia.lacisandi.R
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.data.VaultDatabaseHelper
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.model.normalizeAppKey
import java.util.Locale

class LaciSandiAutofillService : AutofillService() {

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled) return

        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }

        val targetPackage = structure.activityComponent?.packageName.orEmpty()
        if (targetPackage == applicationContext.packageName) {
            callback.onSuccess(null)
            return
        }

        val crypto = KeystoreCrypto(applicationContext)
        if (!crypto.getSecuritySettings().isConfigured) {
            callback.onSuccess(null)
            return
        }

        val parsed = parseAssistStructure(structure)
        val allFieldIds = (parsed.usernameIds + parsed.passwordIds).distinct()
        if (allFieldIds.isEmpty() || (parsed.passwordIds.isEmpty() && !parsed.hasExplicitLoginHint)) {
            callback.onSuccess(null)
            return
        }

        val dbHelper = VaultDatabaseHelper(applicationContext, crypto)
        val entries = dbHelper.getAllEntries()
        val matched = matchEntries(entries, targetPackage, parsed.webDomains).take(4)

        val responseBuilder = FillResponse.Builder()
        var requestCodeSeed = (System.currentTimeMillis() and 0xFFFF).toInt()

        for (entry in matched) {
            val presentation = RemoteViews(packageName, R.layout.autofill_suggestion_item).apply {
                setTextViewText(R.id.autofill_title, entry.username)
                setTextViewText(R.id.autofill_subtitle, "${entry.appName} · LaciSandi")
            }

            val authIntent = Intent(this, AutofillAuthActivity::class.java).apply {
                putExtra(AutofillAuthActivity.EXTRA_ENTRY_ID, entry.id)
                putParcelableArrayListExtra(AutofillAuthActivity.EXTRA_USERNAME_IDS, parsed.usernameIds)
                putParcelableArrayListExtra(AutofillAuthActivity.EXTRA_PASSWORD_IDS, parsed.passwordIds)
            }
            val pending = PendingIntent.getActivity(
                this,
                requestCodeSeed++,
                authIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val datasetBuilder = Dataset.Builder(presentation)
                .setAuthentication(pending.intentSender)
            for (fieldId in allFieldIds) {
                datasetBuilder.setValue(fieldId, null)
            }
            responseBuilder.addDataset(datasetBuilder.build())
        }

        // Always provide manual picker fallback from LaciSandi
        val pickerLabel = if (matched.isEmpty()) "Pilih Akun dari LaciSandi" else "Pilih Akun Lainnya..."
        val pickerSubtitle = if (entries.isEmpty()) {
            "Belum ada akun tersimpan"
        } else {
            "${entries.size} akun tersimpan · Verifikasi dulu"
        }
        val pickerPresentation = RemoteViews(packageName, R.layout.autofill_suggestion_item).apply {
            setTextViewText(R.id.autofill_title, pickerLabel)
            setTextViewText(R.id.autofill_subtitle, pickerSubtitle)
        }
        val pickerIntent = Intent(this, AutofillAuthActivity::class.java).apply {
            putParcelableArrayListExtra(AutofillAuthActivity.EXTRA_USERNAME_IDS, parsed.usernameIds)
            putParcelableArrayListExtra(AutofillAuthActivity.EXTRA_PASSWORD_IDS, parsed.passwordIds)
            putExtra(AutofillAuthActivity.EXTRA_CONTEXT_HINT, parsed.webDomains.firstOrNull() ?: targetPackage)
        }
        val pickerPending = PendingIntent.getActivity(
            this,
            requestCodeSeed,
            pickerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pickerDataset = Dataset.Builder(pickerPresentation)
            .setAuthentication(pickerPending.intentSender)
        for (fieldId in allFieldIds) {
            pickerDataset.setValue(fieldId, null)
        }
        responseBuilder.addDataset(pickerDataset.build())

        callback.onSuccess(responseBuilder.build())
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        callback.onSuccess()
    }

    private data class ParsedStructure(
        val usernameIds: ArrayList<AutofillId>,
        val passwordIds: ArrayList<AutofillId>,
        val webDomains: Set<String>,
        val hasExplicitLoginHint: Boolean
    )

    private fun parseAssistStructure(structure: AssistStructure): ParsedStructure {
        val usernameIds = arrayListOf<AutofillId>()
        val passwordIds = arrayListOf<AutofillId>()
        val webDomains = linkedSetOf<String>()
        var hasExplicitLoginHint = false

        fun traverse(node: AssistStructure.ViewNode) {
            node.webDomain?.trim()?.takeIf { it.isNotEmpty() }?.let {
                webDomains.add(it.lowercase(Locale.ROOT))
            }

            val id = node.autofillId
            if (id != null && (node.autofillType == View.AUTOFILL_TYPE_TEXT || node.className?.contains("EditText") == true)) {
                val hints = node.autofillHints.orEmpty().map { it.lowercase(Locale.ROOT) }
                val hintText = listOfNotNull(node.hint, node.idEntry).joinToString(" ").lowercase(Locale.ROOT)
                val htmlAttrs = node.htmlInfo?.attributes?.joinToString(" ") { "${it.first}:${it.second}" }
                    ?.lowercase(Locale.ROOT)
                    .orEmpty()
                val combined = "$hintText $htmlAttrs"

                val inputVariation = node.inputType and InputType.TYPE_MASK_VARIATION
                val isPasswordInput =
                    (node.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && (
                        inputVariation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                            inputVariation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                            inputVariation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        ) || (
                        (node.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER &&
                            inputVariation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                        )

                val isPasswordHint = hints.any { it.contains("password") } ||
                    isPasswordInput ||
                    combined.contains("password") ||
                    combined.contains("sandi") ||
                    combined.contains("pwd")

                if (isPasswordHint) {
                    if (id !in passwordIds) passwordIds.add(id)
                    hasExplicitLoginHint = true
                } else {
                    val isExplicitUsername = hints.any {
                        it.contains("username") || it.contains("email") || it.contains("phone")
                    } || inputVariation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                        inputVariation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS

                    val isLikelyUsername = isExplicitUsername ||
                        combined.contains("username") ||
                        combined.contains("email") ||
                        combined.contains("e-mail") ||
                        combined.contains("login") ||
                        combined.contains("akun") ||
                        combined.contains("nomor hp") ||
                        combined.contains("phone")

                    if (isExplicitUsername) {
                        hasExplicitLoginHint = true
                    }
                    if (isLikelyUsername && id !in usernameIds) {
                        usernameIds.add(id)
                    }
                }
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChildAt(i))
            }
        }

        for (i in 0 until structure.windowNodeCount) {
            val window = structure.getWindowNodeAt(i)
            val title = window.title?.toString().orEmpty()
            if (title.contains("StatusBar", ignoreCase = true) ||
                title.contains("NavigationBar", ignoreCase = true)
            ) {
                continue
            }
            window.rootViewNode?.let { traverse(it) }
        }

        return ParsedStructure(
            usernameIds = usernameIds,
            passwordIds = passwordIds,
            webDomains = webDomains,
            hasExplicitLoginHint = hasExplicitLoginHint
        )
    }

    private fun matchEntries(
        entries: List<VaultEntry>,
        targetPackage: String,
        webDomains: Set<String>
    ): List<VaultEntry> {
        val domainKeys = webDomains.map { normalizeAppKey("", it) }.toSet()
        val packageTokens = targetPackage.lowercase(Locale.ROOT)
            .split('.')
            .filter { it.length >= 3 && it !in setOf("com", "org", "net", "app", "android", "co", "id") }
            .toSet()

        return entries.filter { entry ->
            val entryKey = entry.groupKey.ifBlank { normalizeAppKey(entry.appName, entry.appUrl) }
            val entryNameNorm = entry.appName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            val entryUrlLower = entry.appUrl.lowercase(Locale.ROOT)

            val matchesDomain = webDomains.any { domain ->
                entryUrlLower.contains(domain) || domain.contains(entryKey)
            } || entryKey in domainKeys

            val matchesPackage = packageTokens.any { token ->
                entryKey == token || entryNameNorm.contains(token) || token.contains(entryKey)
            }

            matchesDomain || matchesPackage
        }
    }
}
