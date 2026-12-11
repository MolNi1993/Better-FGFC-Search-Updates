package lu.fgfc.jobs.data.db

import androidx.room.Entity
import androidx.room.Embedded
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "jobs",
    indices = [
        Index("active"),
        Index("lastChangeState"),
        Index("lastChangeScanId"),
        Index("normalizedCareerGroup")
    ]
)
data class JobEntity(
    @PrimaryKey val identityKey: String,
    val title: String,
    /** Link as published on FGFC (absolute). Null when the card has no link. */
    val linkUrl: String?,
    /** Normalised link used for identity. */
    val canonicalUrl: String?,
    /** Target of the "Postuler ici" button. */
    val applyUrl: String?,
    val region: String?,
    val employer: String?,
    val sector: String?,
    val service: String?,
    val status: String?,
    /** The untouched original "Groupe de traitement" value. Never replaced by the normalised form. */
    val careerGroupRaw: String?,
    val normalizedCareerGroup: String?,
    val workload: String?,
    val contractType: String?,
    val vacancies: String?,
    val applicationDeadline: String?,
    val extraFieldsJson: String,
    /** When this app first discovered the offer. Explicitly not the FGFC publication date. */
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val lastChangedAt: Long,
    val active: Boolean,
    val contentHash: String,
    val lastChangeState: String,
    val lastChangeScanId: Long,
    val detailFetchedAt: Long?
)

@Entity(
    tableName = "job_details",
    foreignKeys = [
        ForeignKey(
            entity = JobEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["identityKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class JobDetailEntity(
    @PrimaryKey val identityKey: String,
    val sourceUrl: String,
    val fetchedAt: Long,
    /** LinkKind name: SKEELED | PDF | WEB. */
    val linkKind: String,
    val pageTitle: String?,
    val description: String?,
    val contactEmail: String?,
    val contactPhone: String?,
    val note: String?
)

/** Offers the user has opened ("Gesehen"). Kept independently of the job rows. */
@Entity(tableName = "seen_jobs")
data class SeenJobEntity(
    @PrimaryKey val identityKey: String,
    val seenAt: Long
)

@Entity(tableName = "scans")
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val scanId: Long = 0L,
    val startedAt: Long,
    val finishedAt: Long?,
    /** RUNNING | SUCCESS | INCOMPLETE | FAILED */
    val status: String,
    /** MANUAL | AUTO_ON_OPEN | BACKGROUND */
    val trigger: String,
    val pagesLoaded: Int = 0,
    val jobsParsed: Int = 0,
    val totalReported: Int? = null,
    val newCount: Int = 0,
    val changedCount: Int = 0,
    val reappearedCount: Int = 0,
    val removedCount: Int = 0,
    val unchangedCount: Int = 0,
    val detailsFetched: Int = 0,
    val isBaseline: Boolean = false,
    val errorMessage: String? = null,
    val warningsJson: String = "[]"
)

/**
 * Membership of the snapshot produced by one *successful* scan. This is what a later scan compares
 * against, which is why a failed or incomplete scan never writes rows here.
 */
@Entity(
    tableName = "snapshot_entries",
    primaryKeys = ["scanId", "identityKey"],
    indices = [Index("scanId"), Index("identityKey")]
)
data class SnapshotEntryEntity(
    val scanId: Long,
    val identityKey: String,
    val contentHash: String
)

@Entity(tableName = "scan_logs", indices = [Index("scanId")])
data class LogEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scanId: Long,
    val timestamp: Long,
    /** DEBUG | INFO | WARN | ERROR */
    val level: String,
    val message: String
)

/** A job together with its (optional) detail-page content, used by the UI and the full-text search. */
data class JobWithDetail(
    @Embedded val job: JobEntity,
    @Relation(parentColumn = "identityKey", entityColumn = "identityKey")
    val detail: JobDetailEntity?
)
