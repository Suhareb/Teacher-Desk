package android.suhareb.teacher.desk.logic

data class GradeInfo(val grade: String, val percentage: Double?, val remarks: String)

/** Default percentage-based grading scale (identical thresholds and wording to the web app). */
fun automaticGrade(score: Double?, maxScore: Double?): GradeInfo {
    if (score == null || !score.isFinite() || maxScore == null || !maxScore.isFinite() || maxScore <= 0) {
        return GradeInfo("—", null, "Enter a score to calculate the grade.")
    }
    val p = score / maxScore * 100
    return when {
        p >= 80 -> GradeInfo("A", p, "Excellent. Keep it up")
        p >= 70 -> GradeInfo("B", p, "Good. Aim higher")
        p >= 60 -> GradeInfo("C", p, "Good effort. Practice more")
        p >= 50 -> GradeInfo("D", p, "Fair. More revision needed")
        p >= 40 -> GradeInfo("E", p, "Below target. Seek help and practise more.")
        else -> GradeInfo("F", p, "Weak. Seek support")
    }
}

const val MISSED_REMARK = "Student did not sit this assessment."
