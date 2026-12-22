package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Temporal: comprueba que CI sale en rojo. Se retira en el siguiente commit. */
class FalloTemporalTest {
    @Test fun falloADrede() = assertEquals("fallo a propósito", 1, 2)
}
