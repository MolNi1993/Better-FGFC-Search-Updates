package lu.fgfc.jobs.data.export

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Dates {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    private val DATE_TIME_SECONDS = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
    private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val FILE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")

    fun dateTime(millis: Long): String = DATE_TIME.format(Instant.ofEpochMilli(millis).atZone(zone))
    fun dateTimeSeconds(millis: Long): String = DATE_TIME_SECONDS.format(Instant.ofEpochMilli(millis).atZone(zone))
    fun date(millis: Long): String = DATE.format(Instant.ofEpochMilli(millis).atZone(zone))
    fun fileStamp(millis: Long): String = FILE.format(Instant.ofEpochMilli(millis).atZone(zone))
}
