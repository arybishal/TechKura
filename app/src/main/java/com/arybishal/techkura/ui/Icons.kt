package com.arybishal.techkura.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Simple line icons (no emoji), drawn as vectors. */
private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

/** Tiny path parser for M/L/H/V/Z absolute commands only. Anything else
 *  (arcs, curves, relative commands) throws — use arcTo() directly instead.
 *  Kept pure/testable: unit tests parse every icon path + build all Icons. */
internal object IconPath {
    sealed interface Op {
        data class Move(val x: Float, val y: Float) : Op
        data class Line(val x: Float, val y: Float) : Op
        data object Close : Op
    }

    fun parse(d: String): List<Op> {
        val bad = d.filter { it.isLetter() && it !in "MLHVZ" }
        require(bad.isEmpty()) { "Unsupported path command(s) '$bad' in: $d" }
        val tokens = Regex("([MLHVZ])|(-?\\d+(?:\\.\\d+)?)").findAll(d).map { it.value }.toList()
        val ops = mutableListOf<Op>()
        var i = 0; var cmd = 'M'; var x = 0f; var y = 0f
        fun num(): Float {
            require(i < tokens.size) { "Path ends mid-command: $d" }
            return tokens[i++].toFloatOrNull()
                ?: throw IllegalArgumentException("Expected number, got '${tokens[i - 1]}' in: $d")
        }
        while (i < tokens.size) {
            val t = tokens[i]
            if (t.length == 1 && t[0] in "MLHVZ") { cmd = t[0]; i++ }
            else require(cmd != 'Z') { "Number after Z without command in: $d" }
            when (cmd) {
                'M' -> { x = num(); y = num(); ops += Op.Move(x, y); cmd = 'L' }
                'L' -> { x = num(); y = num(); ops += Op.Line(x, y) }
                'H' -> { x = num(); ops += Op.Line(x, y) }
                'V' -> { y = num(); ops += Op.Line(x, y) }
                'Z' -> ops += Op.Close
            }
        }
        return ops
    }
}

private fun ImageVector.Builder.line(d: String) {
    path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
        IconPath.parse(d).forEach { op ->
            when (op) {
                is IconPath.Op.Move -> moveTo(op.x, op.y)
                is IconPath.Op.Line -> lineTo(op.x, op.y)
                IconPath.Op.Close -> close()
            }
        }
    }
}

object Icons {
    val Home = icon("home") { line("M3 11 L12 4 L21 11 M5.5 9.5 V20 H18.5 V9.5 M10 20 V14 H14 V20") }
    val News = icon("news") { line("M4 5 H17 V19 H4 Z M17 9 H20 V17.5 M7 9 H14 M7 12.5 H14 M7 16 H11") }
    val Phone = icon("phone") { line("M7 3 H17 V21 H7 Z M10.5 18.5 H13.5") }
    val Compare = icon("compare") { line("M8 4 V20 M16 4 V20 M4.5 7.5 L8 4 L11.5 7.5 M12.5 16.5 L16 20 L19.5 16.5") }
    val Tag = icon("tag") { line("M4 4 H12 L20 12 L12 20 L4 12 Z M8 8 H8.1") }
    val Bookmark = icon("bookmark") { line("M6 3.5 H18 V20.5 L12 15.5 L6 20.5 Z") }
    val Search = icon("search") {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) {
            moveTo(17f, 11f); arcTo(6f, 6f, 0f, true, true, 5f, 11f); arcTo(6f, 6f, 0f, true, true, 17f, 11f)
            moveTo(15.5f, 15.5f); lineTo(20.5f, 20.5f)
        }
    }
    val Back = icon("back") { line("M15 5 L8 12 L15 19") }
    val Share = icon("share") { line("M12 15 V4 M8 7.5 L12 3.5 L16 7.5 M5 12 V20 H19 V12") }
    val Refresh = icon("refresh") {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(19.5f, 12f); arcTo(7.5f, 7.5f, 0f, true, true, 17.3f, 6.7f)
            moveTo(19.8f, 3.8f); lineTo(19.8f, 8f); lineTo(15.6f, 8f)
        }
    }
    val Camera = icon("camera") {
        line("M4 8 H7 L9 5.5 H15 L17 8 H20 V19 H4 Z")
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f) {
            moveTo(15.5f, 13.5f); arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 13.5f); arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 13.5f)
        }
    }
    val Check = icon("check") { line("M4.5 12.5 L9.5 17.5 L19.5 6.5") }
    val Settings = icon("settings") { line("M5 7 H19 M5 12 H19 M5 17 H19 M9 7 H9.1 M15 12 H15.1 M8 17 H8.1") }
    val Bell = icon("bell") { line("M6 16 V11 L8 6.5 L12 5 L16 6.5 L18 11 V16 L19 19 H5 Z M10 21 H14") }
    val Calc = icon("calc") { line("M6 3.5 H18 V20.5 H6 Z M9 7.5 H15 M9 12 H9.1 M12 12 H12.1 M15 12 H15.1 M9 15.5 H9.1 M12 15.5 H12.1 M15 15.5 H15.1") }
    val Copy = icon("copy") { line("M9 9 H20 V20 H9 Z M5 15 H4 V4 H15 V5") }
    val Play = icon("play") { line("M7 4.5 L19 12 L7 19.5 Z") }
    val Pause = icon("pause") { line("M7.5 4.5 V19.5 M16.5 4.5 V19.5") }
    val Stop = icon("stop") { line("M6 6 H18 V18 H6 Z") }
    val Speaker = icon("speaker") { line("M4 9.5 H8 L14 5 V19 L8 14.5 H4 Z M16.5 9.5 L20 12 L16.5 14.5") }
    val Spark = icon("spark") { line("M12 3 L13.8 9.5 L20.5 12 L13.8 14.5 L12 21 L10.2 14.5 L3.5 12 L10.2 9.5 Z") }
    val Apps = icon("apps") { line("M4 4 H10.5 V10.5 H4 Z M13.5 4 H20 V10.5 H13.5 Z M4 13.5 H10.5 V20 H4 Z M13.5 13.5 H20 V20 H13.5 Z") }
    val External = icon("external") { line("M10 5 H5 V19 H19 V14 M14 5 H19 V10 M19 5 L11 13") }
    val Download = icon("download") { line("M12 4 V15 M7.5 10.5 L12 15 L16.5 10.5 M5 19.5 H19") }
}
