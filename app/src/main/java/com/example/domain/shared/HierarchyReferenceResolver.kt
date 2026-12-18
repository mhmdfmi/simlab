package com.example.domain.shared

import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor

/**
 * Pure domain helper for resolving hierarchical master references
 * (`Lab` -> `SchoolMajor`, `AssetCategory` by id or name+scope) consistently
 * across repositories, migration jobs, and data health audits.
 *
 * Backward-compatible: tolerates blank legacy IDs, whitespace, and casing differences.
 */
object HierarchyReferenceResolver {

    data class LabIndex(
        private val byCodeUpper: Map<String, Lab>,
        private val byIdUpper: Map<String, Lab>
    ) {
        fun resolve(labIdOrCode: String?): Lab? {
            val clean = labIdOrCode?.trim()?.uppercase().orEmpty()
            if (clean.isEmpty() || clean == "ALL") return null
            return byCodeUpper[clean] ?: byIdUpper[clean]
        }
    }

    data class MajorIndex(
        private val byId: Map<String, SchoolMajor>,
        private val byCodeUpper: Map<String, SchoolMajor>
    ) {
        val isEmpty: Boolean get() = byId.isEmpty() && byCodeUpper.isEmpty()

        fun resolve(
            majorId: String? = null,
            majorCode: String? = null
        ): SchoolMajor? {
            val cleanId = majorId?.trim().orEmpty()
            if (cleanId.isNotEmpty() && !isSharedMajorToken(cleanId)) {
                byId[cleanId]?.let { return it }
            }
            val cleanCode = majorCode?.trim()?.uppercase().orEmpty()
            if (cleanCode.isNotEmpty() && !isSharedMajorToken(cleanCode)) {
                byCodeUpper[cleanCode]?.let { return it }
            }
            return null
        }

        fun resolveForLab(lab: Lab?): SchoolMajor? {
            if (lab == null || lab.isSharedRoom) return null
            return resolve(lab.majorId, lab.majorCode)
        }
    }

    data class CategoryIndex(
        private val byId: Map<String, AssetCategory>,
        private val byScopeAndName: Map<Pair<CategoryScope, String>, AssetCategory>,
        private val byNameAnyScope: Map<String, AssetCategory>
    ) {
        fun resolve(
            categoryId: String? = null,
            categoryName: String? = null,
            preferredScope: CategoryScope? = null
        ): AssetCategory? {
            val cleanId = categoryId?.trim().orEmpty()
            if (cleanId.isNotEmpty()) {
                byId[cleanId]?.let { return it }
            }
            val normName = normalizeName(categoryName)
            if (normName.isEmpty()) return null
            if (preferredScope != null) {
                byScopeAndName[preferredScope to normName]?.let { return it }
            }
            return byNameAnyScope[normName]
        }
    }

    fun indexLabs(labs: List<Lab>): LabIndex {
        val byCode = HashMap<String, Lab>(labs.size * 2)
        val byId = HashMap<String, Lab>(labs.size * 2)
        labs.forEach { lab ->
            val codeKey = lab.code.trim().uppercase()
            if (codeKey.isNotEmpty()) byCode.putIfAbsent(codeKey, lab)
            val idKey = lab.id.trim().uppercase()
            if (idKey.isNotEmpty()) byId.putIfAbsent(idKey, lab)
        }
        return LabIndex(byCode, byId)
    }

    fun indexMajors(majors: List<SchoolMajor>): MajorIndex {
        val byId = HashMap<String, SchoolMajor>(majors.size * 2)
        val byCode = HashMap<String, SchoolMajor>(majors.size * 2)
        majors.forEach { major ->
            val idKey = major.id.trim()
            if (idKey.isNotEmpty()) byId.putIfAbsent(idKey, major)
            val codeKey = major.code.trim().uppercase()
            if (codeKey.isNotEmpty()) byCode.putIfAbsent(codeKey, major)
        }
        return MajorIndex(byId, byCode)
    }

    fun indexCategories(categories: List<AssetCategory>): CategoryIndex {
        val byId = HashMap<String, AssetCategory>(categories.size * 2)
        val byScopeAndName = HashMap<Pair<CategoryScope, String>, AssetCategory>(categories.size * 2)
        val byName = HashMap<String, AssetCategory>(categories.size * 2)
        categories.forEach { cat ->
            val idKey = cat.id.trim()
            if (idKey.isNotEmpty()) byId.putIfAbsent(idKey, cat)
            val normName = normalizeName(cat.name)
            if (normName.isNotEmpty()) {
                byScopeAndName.putIfAbsent(cat.effectiveScope() to normName, cat)
                byName.putIfAbsent(normName, cat)
            }
        }
        return CategoryIndex(byId, byScopeAndName, byName)
    }

    fun resolveLab(labIdOrCode: String?, labs: List<Lab>): Lab? =
        indexLabs(labs).resolve(labIdOrCode)

    fun resolveCategory(
        categoryId: String?,
        categoryName: String?,
        preferredScope: CategoryScope?,
        categories: List<AssetCategory>
    ): AssetCategory? = indexCategories(categories).resolve(categoryId, categoryName, preferredScope)

    fun isSharedMajorToken(value: String?): Boolean {
        val upper = value?.trim()?.uppercase().orEmpty()
        return upper == Lab.SHARED_MAJOR_ID.uppercase() ||
            upper == Lab.SHARED_MAJOR_CODE.uppercase() ||
            upper == "ALL"
    }

    /**
     * Checks whether a record's `(majorId, majorCode)` metadata is populated and valid
     * against the known master majors (treating shared/UMUM rooms as valid).
     */
    fun isMajorMetadataValid(
        majorId: String?,
        majorCode: String?,
        majorIndex: MajorIndex
    ): Boolean {
        val cleanId = majorId?.trim().orEmpty()
        val cleanCode = majorCode?.trim().orEmpty()
        if (cleanId.isEmpty() || cleanCode.isEmpty()) return false
        if (isSharedMajorToken(cleanCode) || isSharedMajorToken(cleanId)) return true
        if (majorIndex.isEmpty) return true
        return majorIndex.resolve(cleanId, cleanCode) != null
    }

    /**
     * Returns the canonical `(majorId, majorCode)` pair to backfill from a parent [lab].
     */
    fun expectedMajorPair(lab: Lab): Pair<String, String> =
        lab.effectiveMajorId() to lab.effectiveMajorCode()

    private fun normalizeName(raw: String?): String =
        raw?.trim()?.replace(Regex("\\s+"), " ")?.lowercase().orEmpty()
}
