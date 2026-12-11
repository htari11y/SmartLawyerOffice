package com.smartlawyer.office.domain.security

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.SecureRandom

class SecurityAndBackupManager(context: Context) {
    private val appContext = context.applicationContext
    private val securePrefs = EncryptedSharedPreferences.create(
        appContext,
        "smart_lawyer_secure_vault",
        MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    @Synchronized
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val encoded = securePrefs.getString(KEY_DB_PASSPHRASE, null)
        if (encoded != null) {
            return Base64.decode(encoded, Base64.NO_WRAP)
        }

        val keyBytes = ByteArray(32).also(SecureRandom()::nextBytes)
        val saved = securePrefs.edit()
            .putString(KEY_DB_PASSPHRASE, Base64.encodeToString(keyBytes, Base64.NO_WRAP))
            .commit()
        check(saved) { "Could not persist the database encryption key." }
        return keyBytes
    }

    fun authenticateLawyer(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val capability = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (capability != BiometricManager.BIOMETRIC_SUCCESS) {
            onError("لا تتوفر وسيلة تحقق مناسبة على هذا الجهاز.")
            return
        }

        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("مكتب المحامي الذكي – التحقق الأمني")
            .setSubtitle("تحقق من هويتك للوصول إلى ملفات المكتب")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    suspend fun createEncryptedBackup(
        backupPassword: String,
        archiveRootFolder: File,
        destinationZipFile: File
    ): Result<File> {
        return Result.failure(
            UnsupportedOperationException(
                "Backup is not implemented. Database checkpointing, key wrapping, and safe archive replacement are required."
            )
        )
    }

    suspend fun restoreEncryptedBackup(
        backupPassword: String,
        backupZipFile: File,
        targetArchiveFolder: File
    ): Result<Unit> {
        return Result.failure(
            UnsupportedOperationException(
                "Restore is not implemented. Archive validation, database key restoration, and atomic replacement are required."
            )
        )
    }

    private companion object {
        const val KEY_DB_PASSPHRASE = "db_aes_key"
    }
}
