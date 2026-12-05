package co.cuentasclaras.app

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class AcademicTest {
    private val math=Subject("Cálculo",credits=4.0,rows=listOf(Grade("Parcial",30.0,4.0),Grade("Final",40.0,null,3.5),Grade("Taller",30.0)))
    @Test fun predictionsAndScales() {
        val r=math.result(3.0)
        assertEquals(1.2,r.earned,1e-8);assertEquals(30.0,r.graded,0.0);assertEquals(4.0/3.0,r.need!!,1e-8)
        assertFalse(r.final)
        assertTrue(math.copy(rows=listOf(Grade(p=80.0,g=0.0),Grade(p=30.0))).result(3.0).over)
        assertEquals(0.0,Subject("Nota cero",rows=listOf(Grade(p=100.0,g=0.0))).result(3.0).earned,0.0)
    }
    @Test fun differentSemesterAndCareerAverages() {
        val completed=Subject("Física",credits=2.0,rows=listOf(Grade(p=100.0,g=3.0)))
        val p=Period(subjects=listOf(math,completed,completed.copy(id=id(),cancelled=true)))
        val b=Book(listOf(p))
        assertEquals(22.0/6,p.average(b)!!,1e-6)
        assertEquals(3.0,b.careerAverage()!!,1e-6)
        val missing=p.copy(subjects=listOf(math.copy(credits=null),completed))
        assertEquals(3.5,missing.average(b)!!,1e-6)
    }
    @Test fun portableBackupAndLegacyMerge() {
        val s=math.copy(blocks=listOf(Block(1,"09:00","11:00")))
        val p=Period("2026-2",subjects=listOf(s),absences=mapOf("2026-11-02" to setOf(s.id)))
        val b=Book(listOf(Period(),p),p.id,3.0,5.0,20.0,160)
        assertEquals(b,Backup.decode(Backup.encode(b)))
        val old=JSONObject(Backup.encode(b)).apply {remove("semesters")}
        val merged=Backup.decode(old.toString(),b)
        assertEquals(2,merged.active.subjects.size)
        assertEquals(2,merged.active.absences.getValue("2026-11-02").size)
        val removed=merged.active.remove(merged.active.subjects.last())
        assertEquals(p.absences,removed.absences)
    }
    @Test fun attendanceCountsDistinctDaysIncludingBoundaries() {
        val s=math.copy(blocks=listOf(Block(1),Block(1,"10:00","12:00"),Block(3)))
        val p=Period(start="2026-11-02",end="2026-11-11")
        assertEquals(2,p.allowed(s,50.0));assertEquals(0,p.allowed(s,0.0));assertNull(p.allowed(s,null))
    }
    @Test fun reviewImportsBeforeMutation() {
        val p=Period(subjects=listOf(math));val b=Book(listOf(p))
        val schedule="""{"materias":[{"nombre":"Calculo","bloques":[{"dia":1,"inicio":"8:00","fin":"10:00"}]}]}"""
        val planned=planImport(schedule,"Horario",b)
        val s=planned.book.active.subjects.single()
        assertEquals(math.id,s.id);assertEquals(math.rows,s.rows);assertTrue(math.blocks.isEmpty())
        assertEquals("08:00",s.blocks.single().start)
        assertThrows(IllegalArgumentException::class.java){planImport(schedule.replace("10:00","07:00"),"Horario",b)}
        val curriculum="""{"semestres":[{"nombre":"Semestre 1","materias":[{"nombre":"Cálculo","creditos":4},{"nombre":"Bases de datos","creditos":3}]}]}"""
        assertEquals(2,planImport(curriculum,"Malla curricular",b).book.active.subjects.size)
        val cancelled="""{"materias":[{"nombre":"Cálculo","estado":"cancelada","evidenciaCancelacion":"Materia cancelada"}]}"""
        assertTrue(planImport(cancelled,"Notas",b).book.active.subjects.single().cancelled)
    }
    @Test fun qrInteroperatesWithWebIncludingUnicodeAndReorderedParts() {
        val book=Backup.encode(Book(listOf(Period("Física 🧪",subjects=listOf(math)))))
        val codes=QrCodec.parts(book)
        assertEquals(book,QrCodec.join(codes.reversed()+codes.first()))
        val compressed="N4IgtghgLgpgTgSwiAXCAYgW4M4IMYQAEgfBuBXuyADQgB2A9lMigCwB0ArAL5A="
        assertEquals(compressed,QrCodec.compress("""{"materia":"Física 🧪","nota":4.5}"""))
        assertEquals("""{"materia":"Física 🧪","nota":4.5}""",QrCodec.join(listOf("CCQR1|WEB9|1|1|LZ1:"+compressed)))
        assertThrows(Exception::class.java){QrCodec.join(listOf("CCQR1|WEB9|1|1|LZ1:broken"))}
    }
}
