package de.playground.rezepte.data

import de.playground.rezepte.model.Category
import de.playground.rezepte.model.Recipe
import de.playground.rezepte.model.Section
import de.playground.rezepte.model.ShoppingItem
import de.playground.rezepte.model.WeekPlan
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {

    @Test
    fun roundTripWithImages() {
        val src = Files.createTempDirectory("src").toFile()
        val dst = Files.createTempDirectory("dst").toFile()
        val img = File(src, "abc-123.img").apply { writeBytes(ByteArray(2000) { it.toByte() }) }
        val recipes = listOf(
            Recipe(id = "a", title = "Lasagne", sourceUrl = "https://x/a", imageFile = img.absolutePath,
                ingredients = listOf(Section("Sauce", listOf("1 Zwiebel")))),
            Recipe(id = "b", title = "Suppe", sourceUrl = "https://x/b", imageUrl = "https://x/b.jpg"),
        )
        val data = BackupData(
            createdAt = 1L,
            recipes = recipes,
            weekPlan = WeekPlan().with(2, listOf("a", "b")),
            shopping = listOf(ShoppingItem("s1", "1 Zwiebel", Category.PRODUCE, "a", "Lasagne", checked = true)),
        )
        val bytes = ByteArrayOutputStream().also { Backup.write(it, data) }.toByteArray()
        val back = Backup.read(ByteArrayInputStream(bytes), dst)

        assertEquals(listOf("Lasagne", "Suppe"), back.recipes.map { it.title })
        assertEquals(listOf("Sauce"), back.recipes[0].ingredients.map { it.title })
        val restored = File(back.recipes[0].imageFile!!)
        assertEquals(dst, restored.parentFile)
        assertArrayEquals(img.readBytes(), restored.readBytes())
        assertNull(back.recipes[1].imageFile)
        assertEquals("https://x/b.jpg", back.recipes[1].imageUrl)
        assertEquals(listOf("a", "b"), back.weekPlan.days[2])
        assertEquals(data.shopping, back.shopping)
    }

    @Test
    fun rejectsPathTraversalAndForeignZips() {
        val dst = Files.createTempDirectory("dst").toFile()
        val evil = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("images/../../evil.sh")); z.write(1); z.closeEntry()
                z.putNextEntry(ZipEntry("backup.json")); z.write("""{"recipes":[]}""".toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        Backup.read(ByteArrayInputStream(evil), dst)
        assertTrue(dst.listFiles()!!.isEmpty())
        assertTrue(!File(dst.parentFile.parentFile, "evil.sh").exists())

        val foreign = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("foo.txt")); z.write(1); z.closeEntry() }
        }.toByteArray()
        try {
            Backup.read(ByteArrayInputStream(foreign), dst)
            throw AssertionError("expected InvalidBackup")
        } catch (e: Backup.InvalidBackup) {
        }
    }
}
