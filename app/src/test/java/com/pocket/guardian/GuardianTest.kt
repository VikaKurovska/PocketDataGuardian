package com.pocket.guardian
import org.junit.Assert.*
import org.junit.Test
class GuardianTest {
 private val t=Tx("A","2026-08-01","2026-08-01","Shop","Shopping",1234)
 private fun c(rows:List<Tx>,sync:List<String> = emptyList())=Case("T","test","U","2026-08-01","2026-08-14",sync,rows,0,emptyList(),false)
 @Test fun clean(){assertEquals(1234,Guardian.analyze(c(listOf(t))).total);assertFalse(Guardian.analyze(c(listOf(t))).blocked)}
 @Test fun duplicate(){val case=c(listOf(t,t.copy(id="B")));assertTrue(Guardian.analyze(case).blocked);assertEquals(1234,Guardian.analyze(case,setOf("B")).total);assertFalse(Guardian.analyze(case,setOf("B")).blocked)}
 @Test fun sync(){assertTrue(Guardian.analyze(c(listOf(t),listOf("S"))).blocked)}
 @Test fun late(){assertEquals(0,Guardian.analyze(c(listOf(t.copy(imported="2026-08-15")))).total)}
 @Test fun category(){assertEquals(mapOf("Dining" to 1234),Guardian.analyze(c(listOf(t)),corrections=mapOf("A" to "Dining")).categories)}
}
