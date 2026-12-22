package com.smartlawyer.office.domain.security

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.smartlawyer.office.data.local.SmartLawyerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.*
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class SecurityAndBackupManager(context: Context) {
    private val appContext = context.applicationContext
    private val securePrefs = EncryptedSharedPreferences.create(
        appContext, "smart_lawyer_secure_vault",
        MasterKey.Builder(appContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    @Synchronized
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val encoded = securePrefs.getString(KEY_DB_PASSPHRASE, null)
        if (encoded != null) return Base64.decode(encoded, Base64.NO_WRAP)
        val keyBytes = ByteArray(32).also(SecureRandom()::nextBytes)
        val saved = securePrefs.edit().putString(KEY_DB_PASSPHRASE, Base64.encodeToString(keyBytes, Base64.NO_WRAP)).commit()
        check(saved) { "Could not persist the database encryption key." }
        return keyBytes
    }

    fun authenticateLawyer(activity: FragmentActivity, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val auth = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(activity).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            onError("لا تتوفر وسيلة تحقق مناسبة على هذا الجهاز.")
            return
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { onSuccess() }
            override fun onAuthenticationError(c: Int, e: CharSequence) { onError(e.toString()) }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle("مكتب المحامي الذكي – التحقق الأمني")
            .setSubtitle("تحقق من هويتك للوصول إلى ملفات المكتب")
            .setAllowedAuthenticators(auth).build())
    }

    private fun deriveKey(password: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256").digest(password.trim().toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }

    suspend fun createEncryptedBackup(backupPassword: String, archiveRootFolder: File, destinationZipFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(backupPassword.trim().length >= 4) { "يرجى إدخال كلمة مرور من 4 أحرف على الأقل." }
            runCatching {
                val db = SmartLawyerDatabase.getInstance(appContext)
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
            }
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("db_key.bin"))
                zos.write(getOrCreateDatabasePassphrase())
                zos.closeEntry()
                val dbDir = appContext.getDatabasePath("smart_lawyer_office.db").parentFile
                dbDir?.listFiles()?.filter { it.isFile && it.name.startsWith("smart_lawyer_office") }?.forEach { f ->
                    zos.putNextEntry(ZipEntry("databases/${f.name}"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
                if (archiveRootFolder.exists()) {
                    archiveRootFolder.walkTopDown().filter { it.isFile }.forEach { f ->
                        zos.putNextEntry(ZipEntry("archive/${f.relativeTo(archiveRootFolder).path}"))
                        f.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            val iv = ByteArray(12).also(SecureRandom()::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(backupPassword), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(baos.toByteArray())
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val finalFile = if (dl != null && (dl.exists() || dl.mkdirs())) File(dl, "SmartLawyer_Backup_$stamp.slb") else destinationZipFile.apply { parentFile?.mkdirs() }
            FileOutputStream(finalFile).use { it.write(iv); it.write(encrypted) }
            finalFile
        }
    }

    suspend fun restoreEncryptedBackupFromUri(backupPassword: String, backupUri: Uri, targetArchiveFolder: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(backupPassword.trim().length >= 4) { "أدخل كلمة مرور النسخة الاحتياطية." }
            val allBytes = appContext.contentResolver.openInputStream(backupUri)?.use { it.readBytes() } ?: throw IllegalStateException("تعذر قراءة الملف.")
            require(allBytes.size > 28) { "ملف النسخة الاحتياطية غير صالح." }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(backupPassword), GCMParameterSpec(128, allBytes.copyOfRange(0, 12)))
            val plainZip = runCatching { cipher.doFinal(allBytes.copyOfRange(12, allBytes.size)) }.getOrElse { throw IllegalArgumentException("كلمة المرور غير صحيحة!") }
            val dbDir = appContext.getDatabasePath("smart_lawyer_office.db").parentFile?.apply { mkdirs() }
            dbDir?.listFiles()?.filter { it.name.startsWith("smart_lawyer_office") }?.forEach { it.delete() }
            targetArchiveFolder.mkdirs()
            ZipInputStream(ByteArrayInputStream(plainZip)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        when {
                            entry.name == "db_key.bin" -> securePrefs.edit().putString(KEY_DB_PASSPHRASE, Base64.encodeToString(zis.readBytes(), Base64.NO_WRAP)).commit()
                            entry.name.startsWith("databases/") && dbDir != null -> FileOutputStream(File(dbDir, entry.name.removePrefix("databases/"))).use { zis.copyTo(it) }
                            entry.name.startsWith("archive/") -> {
                                val out = File(targetArchiveFolder, entry.name.removePrefix("archive/")).apply { parentFile?.mkdirs() }
                                FileOutputStream(out).use { zis.copyTo(it) }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
    }

    private companion object { const val KEY_DB_PASSPHRASE = "db_aes_key" }
}
