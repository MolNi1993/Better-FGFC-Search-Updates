package lu.fgfc.jobs.data.parser

/** The fields the app understands on an FGFC job card. */
enum class JobFieldId {
    REGION,
    EMPLOYER,
    SECTOR,
    SERVICE,
    STATUS,
    CAREER_GROUP,
    WORKLOAD,
    CONTRACT_TYPE,
    VACANCIES,
    DEADLINE
}

/**
 * All French labels used by FGFC, and only here.
 *
 * Matching uses [TextNorm.key], i.e. it is independent of accents, apostrophe style, case and
 * spacing. Labels that are not listed are kept as "extra fields" instead of being dropped.
 */
object FgfcFields {

    private val LABELS: Map<JobFieldId, List<String>> = mapOf(
        JobFieldId.REGION to listOf("Région", "Region"),
        JobFieldId.EMPLOYER to listOf("Employeur", "Employeur / Commune", "Commune", "Administration"),
        JobFieldId.SECTOR to listOf("Secteur", "Secteur d'activité"),
        JobFieldId.SERVICE to listOf("Service", "Département", "Departement"),
        JobFieldId.STATUS to listOf("Statut", "Status"),
        JobFieldId.CAREER_GROUP to listOf(
            "Groupe de traitement", "Groupe d'indemnité", "Groupe de salaire", "Carrière", "Rémunération"
        ),
        JobFieldId.WORKLOAD to listOf("Tâche", "Temps de travail", "Durée de travail"),
        JobFieldId.CONTRACT_TYPE to listOf("Contrat", "Type de contrat"),
        JobFieldId.VACANCIES to listOf("Nombre de postes vacants", "Postes vacants", "Nombre de postes"),
        JobFieldId.DEADLINE to listOf("Date limite de candidature", "Date limite", "Délai de candidature")
    )

    private val BY_KEY: Map<String, JobFieldId> = buildMap {
        LABELS.forEach { (id, labels) -> labels.forEach { put(TextNorm.key(it), id) } }
    }

    fun fieldFor(label: String?): JobFieldId? = BY_KEY[TextNorm.key(label)]

    /** "1 poste(s) vacant(s)", "plusieurs poste(s) vacant(s)". */
    val VACANCY_LINE = Regex("poste\\(?s?\\)?\\s+vacant", RegexOption.IGNORE_CASE)

    const val DEADLINE_LABEL = "Date limite de candidature"
}
