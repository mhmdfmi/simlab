package com.example.domain

import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.shared.HierarchyReferenceResolver

class HierarchyReferenceResolverTest {

    private val majors = listOf(
        SchoolMajor(id = "maj_tkj", code = "TKJ", name = "Teknik Komputer & Jaringan"),
        SchoolMajor(id = "maj_rpl", code = "RPL", name = "Rekayasa Perangkat Lunak")
    )
    private val labs = listOf(
        Lab(id = "doc_tkj1", code = "TKJ1", name = "Lab TKJ 1", majorId = "maj_tkj", majorCode = "TKJ"),
        Lab(id = "doc_aula", code = "LAB_UMUM", name = "Lab Umum", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true)
    )
    private val categories = listOf(
        AssetCategory(id = "cat_inv_net", name = "Jaringan", scope = CategoryScope.INVENTORY.code),
        AssetCategory(id = "cat_bhp_net", name = "Jaringan", scope = CategoryScope.CONSUMABLE.code),
        AssetCategory(id = "cat_bhp_cable", name = "Kabel & Konektor", scope = CategoryScope.CONSUMABLE.code)
    )

    @Test
    fun labIndex_resolvesByCodeOrIdCaseInsensitivelyAndIgnoresAll() {
        val index = HierarchyReferenceResolver.indexLabs(labs)
        assertEquals("TKJ1", index.resolve(" tkj1 ")?.code)
        assertEquals("TKJ1", index.resolve("DOC_TKJ1")?.code)
        assertNull(index.resolve("ALL"))
        assertNull(index.resolve(""))
        assertNull(index.resolve("MISSING_LAB"))
    }

    @Test
    fun majorIndex_validatesDedicatedAndSharedRooms() {
        val index = HierarchyReferenceResolver.indexMajors(majors)
        assertTrue(HierarchyReferenceResolver.isMajorMetadataValid("maj_tkj", "TKJ", index))
        assertTrue(HierarchyReferenceResolver.isMajorMetadataValid(Lab.SHARED_MAJOR_ID, Lab.SHARED_MAJOR_CODE, index))
        assertFalse(HierarchyReferenceResolver.isMajorMetadataValid("", "TKJ", index))
        assertFalse(HierarchyReferenceResolver.isMajorMetadataValid("maj_tkj", "", index))
        assertFalse(HierarchyReferenceResolver.isMajorMetadataValid("maj_deleted", "OLD", index))
        assertEquals("maj_tkj", index.resolveForLab(labs[0])?.id)
        assertNull(index.resolveForLab(labs[1]))
    }

    @Test
    fun categoryIndex_prefersIdThenScopeAndNameThenAnyScope() {
        val index = HierarchyReferenceResolver.indexCategories(categories)
        assertEquals("cat_inv_net", index.resolve("cat_inv_net", "Kabel & Konektor", CategoryScope.CONSUMABLE)?.id)
        assertEquals("cat_bhp_net", index.resolve(null, "  jaringan ", CategoryScope.CONSUMABLE)?.id)
        assertEquals("cat_inv_net", index.resolve("", "Jaringan", CategoryScope.INVENTORY)?.id)
        assertEquals("cat_bhp_cable", index.resolve("", "Kabel & Konektor", CategoryScope.PROCUREMENT)?.id)
        assertNull(index.resolve("", "Unknown Category", CategoryScope.CONSUMABLE))
    }
}
