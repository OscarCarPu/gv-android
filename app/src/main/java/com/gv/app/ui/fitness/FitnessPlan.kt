package com.gv.app.ui.fitness

// The static part of the gym plan, as written by the user (in Spanish). Kept in step with
// gv-web's src/lib/domains/fitness/routines.ts; the exercises themselves come from gv-api.

data class RoutineInfo(val title: String, val focus: String)

val ROUTINE_INFO = mapOf(
    "A" to RoutineInfo("Día A", "Cuerpo completo · máquinas"),
    "B" to RoutineInfo("Día B", "Cuerpo completo · mancuernas y polea"),
    "C" to RoutineInfo("Día C", "Cuerpo completo · unilateral y cadera"),
)

const val SESSION_TITLE = "Cada sesión (1 h 30)"

val SESSION_STEPS = listOf(
    "Calentamiento (10 min): bici o caminar, y movilidad de cadera y hombros",
    "Fuerza (50 min): la tabla del día",
    "Cardio (25 min): cinta inclinada, bici o elíptica, a un ritmo en el que puedas hablar con frases cortas",
    "Estiramientos (5 min)",
)

const val OPTIONAL_DAY = "4º día (opcional): 45-60 min de cardio suave, natación o una caminata larga."

const val STRETCHES_TITLE = "Estiramientos (5 min)"

val STRETCHES = listOf(
    "Isquios: 30 s por pierna",
    "Cuádriceps de pie, talón al glúteo: 30 s por pierna",
    "Flexores de cadera en zancada baja: 30 s por lado",
    "Pecho en el marco de una puerta o en una columna: 30 s",
    "Postura del niño: 45 s",
)

const val PROGRESSION_TITLE = "Progresión"

val PROGRESSION = listOf(
    "Semanas 1-2: aprende la técnica con poco peso.",
    "Termina cada serie con 2 repeticiones de sobra.",
    "Cuando completes todas las series con las repeticiones de la tabla, sube el peso un escalón la sesión siguiente.",
)
