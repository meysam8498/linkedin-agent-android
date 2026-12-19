package app.linkedinagent

import app.linkedinagent.core.HumanizerData
import app.linkedinagent.core.RepoAssets
import app.linkedinagent.workflow.RepoCatalog
import app.linkedinagent.workflow.WorkflowId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoAssetsTest {

    @Test
    fun `all eleven skills are bundled`() {
        assertEquals(11, WorkflowId.entries.size)
        for (workflow in WorkflowId.entries) {
            val skill = RepoAssets.skillMarkdown(workflow.skillDir!!)
            assertTrue("empty skill for ${workflow.name}", skill.length > 500)
            assertTrue("missing frontmatter for ${workflow.name}", skill.contains("name:"))
        }
    }

    @Test
    fun `the twenty one hook formulas load`() {
        val hooks = RepoCatalog().hooks
        assertEquals(21, hooks.size)
        assertTrue(hooks.any { it.number == 17 && it.name == "Time Anchor" })
    }

    @Test
    fun `the profile rubric is ten parts and one hundred points`() {
        val catalog = RepoCatalog()
        assertEquals(10, catalog.rubric.size)
        assertEquals(100, catalog.rubricTotal)
    }

    @Test
    fun `the humanizer word lists load`() {
        val data = HumanizerData.bundled()
        assertTrue(data.swaps.size > 90)
        assertTrue(data.cuts.size > 20)
        assertTrue(data.watch.size > 10)
        assertEquals("use", data.swaps["leverage"])
        assertTrue(data.cuts.contains("let that sink in"))
    }

    @Test
    fun `every workflow field is valid`() {
        for (workflow in WorkflowId.entries) {
            assertTrue("no fields for ${workflow.name}", workflow.fields.isNotEmpty())
            assertTrue("no required field for ${workflow.name}", workflow.fields.any { it.required })
            for (field in workflow.fields) {
                assertTrue(field.key.isNotBlank())
                assertTrue(field.promptLabel.isNotBlank())
                assertTrue(field.labelRes != 0)
            }
        }
    }
}
