package com.smartlawyer.office.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object ClientTypes {
    const val NATURAL = "شخص طبيعي"
    const val LEGAL_ENTITY = "شخص اعتباري"
}

@Entity(
    tableName = "client_audit_logs",
    foreignKeys = [ForeignKey(
        entity = ClientEntity::class,
        parentColumns = ["clientId"],
        childColumns = ["clientId"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("clientId")]
)
data class ClientAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val clientId: Long,
    val fieldName: String,
    val oldValue: String?,
    val newValue: String?,
    val changedAt: Long = System.currentTimeMillis()
)

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE clients ADD COLUMN serialNumber INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE clients SET serialNumber = clientId WHERE serialNumber = 0")
        db.execSQL("ALTER TABLE clients ADD COLUMN clientType TEXT NOT NULL DEFAULT 'شخص طبيعي'")
        db.execSQL("ALTER TABLE clients ADD COLUMN nationality TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN idType TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN professionOrRole TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN secondaryPhone TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN email TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN companyName TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN legalRepresentativeName TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN legalRepresentativeRole TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN legalRepresentativeContact TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN powerOfAttorneyNumber TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN powerOfAttorneyDate TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN powerOfAttorneyIssuer TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN powerOfAttorneyNotes TEXT")
        db.execSQL("ALTER TABLE clients ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE clients ADD COLUMN archivedAt INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS client_audit_logs (logId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, clientId INTEGER NOT NULL, fieldName TEXT NOT NULL, oldValue TEXT, newValue TEXT, changedAt INTEGER NOT NULL, FOREIGN KEY(clientId) REFERENCES clients(clientId) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_client_audit_logs_clientId ON client_audit_logs(clientId)")
    }
}
