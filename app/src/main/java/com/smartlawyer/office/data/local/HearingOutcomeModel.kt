package com.smartlawyer.office.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object HearingStatuses {
    const val HELD = "انعقدت"
    const val POSTPONED = "تأجلت"
    const val STRUCK_OFF = "شُطبت"
    const val RESERVED_FOR_JUDGMENT = "حُجزت للحكم"
    const val JUDGMENT_ISSUED = "صدر الحكم"

    val ALL = listOf(HELD, POSTPONED, STRUCK_OFF, RESERVED_FOR_JUDGMENT, JUDGMENT_ISSUED)
}

@Entity(
    tableName = "hearing_audit_logs",
    foreignKeys = [ForeignKey(
        entity = HearingEntity::class,
        parentColumns = ["hearingId"],
        childColumns = ["hearingId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("hearingId")]
)
data class HearingAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val hearingId: Long,
    val fieldName: String,
    val oldValue: String?,
    val newValue: String?,
    val changedAt: Long = System.currentTimeMillis()
)

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE hearings ADD COLUMN postponementReason TEXT")
        db.execSQL("ALTER TABLE hearings ADD COLUMN resultRecordedAt INTEGER")
        db.execSQL("ALTER TABLE hearings ADD COLUMN previousHearingId INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS hearing_audit_logs (logId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, hearingId INTEGER NOT NULL, fieldName TEXT NOT NULL, oldValue TEXT, newValue TEXT, changedAt INTEGER NOT NULL, FOREIGN KEY(hearingId) REFERENCES hearings(hearingId) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_hearing_audit_logs_hearingId ON hearing_audit_logs(hearingId)")
    }
}
