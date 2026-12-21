package com.ikylalok.qr.ui.studio

enum class SubjectShape(val label: String) {
    ELLIPSE("ELLIPSE"),
    RECTANGLE("RECTANGLE"),
    OFF("OFF"),
}

enum class OutputFormat(val label: String) {
    CARD("CARD"),
    STAMP("STAMP"),
}

enum class ExportScale(val multiplier: Int, val pixelSize: Int) {
    X1(1, 703),
    X2(2, 1443),
    X4(4, 2886),
    X6(6, 4329),
    X8(8, 5772),
}

enum class StudioTab(val label: String) {
    CONTENT("01 CONTENT"),
    IMAGE("02 IMAGE"),
    SUBJECT("03 SUBJECT"),
}

enum class ReadabilityStatus {
    GOOD,
    WARN,
    BAD,
}

data class ReadabilityReport(
    val status: ReadabilityStatus = ReadabilityStatus.GOOD,
    val label: String = "",
    val detail: String = "",
)

data class StudioState(
    val link: String = "https://example.com",
    val zoom: Float = 1f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val opacity: Float = 100f,
    val subjectShape: SubjectShape = SubjectShape.ELLIPSE,
    val outlineOnly: Boolean = true,
    val subjectX: Float = 0f,
    val subjectY: Float = 8f,
    val subjectWidth: Float = 58f,
    val subjectHeight: Float = 80f,
    val softEdge: Float = 35f,
    val dotsOnSubject: Float = 40f,
    val dotsOnBackground: Float = 100f,
    val scanProtection: Float = 50f,
    val format: OutputFormat = OutputFormat.CARD,
    val scale: ExportScale = ExportScale.X4,
) {
    companion object {
        val DEFAULT = StudioState()

        fun presetForArtwork(): StudioState = DEFAULT.copy(
            zoom = 1f,
            posX = 0f,
            posY = 0f,
            opacity = 100f,
            subjectShape = SubjectShape.ELLIPSE,
            subjectX = 0f,
            subjectY = 4f,
            subjectWidth = 58f,
            subjectHeight = 74f,
            softEdge = 35f,
            dotsOnSubject = 38f,
            dotsOnBackground = 100f,
            scanProtection = 55f,
        )
    }
}
