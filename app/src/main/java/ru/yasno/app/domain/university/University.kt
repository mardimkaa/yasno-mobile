package ru.yasno.app.domain.university

data class University(
    val id: String,
    val name: String,
    val fullName: String = name,
    val shortName: String = name,
    val city: String = "",
    val address: String = "",
    val siteUrl: String = "",
    val isActive: Boolean = true,
)

object UniversityCatalog {
    val initialUniversities: List<University> =
        listOf(
            University(
                id = "mpu",
                name = "Московский Политех",
                fullName = "Московский Политехнический университет",
                shortName = "Московский Политех",
                city = "Москва",
                siteUrl = "https://mospolytech.ru",
            ),
            University(
                id = "msu",
                name = "МГУ имени М.В. Ломоносова",
                fullName = "Московский государственный университет имени М.В. Ломоносова",
                shortName = "МГУ имени М.В. Ломоносова",
                city = "Москва",
                siteUrl = "https://www.msu.ru",
            ),
        )
}
