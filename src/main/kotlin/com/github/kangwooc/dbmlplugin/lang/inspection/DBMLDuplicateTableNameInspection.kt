package com.github.kangwooc.dbmlplugin.lang.inspection

import com.github.kangwooc.dbmlplugin.lang.psi.DBMLEnumDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLFile
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLNamedElement
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLProjectDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableGroupDecl
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil

class DBMLDuplicateTableNameInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitFile(file: PsiFile) {
                if (file !is DBMLFile) return

                reportDuplicates(
                    holder,
                    PsiTreeUtil.findChildrenOfType(file, DBMLTableDecl::class.java).toList(),
                    "table"
                )
                reportDuplicates(
                    holder,
                    PsiTreeUtil.findChildrenOfType(file, DBMLEnumDecl::class.java).toList(),
                    "enum"
                )
                reportDuplicates(
                    holder,
                    PsiTreeUtil.findChildrenOfType(file, DBMLProjectDecl::class.java).toList(),
                    "project"
                )
                reportDuplicates(
                    holder,
                    PsiTreeUtil.findChildrenOfType(file, DBMLTableGroupDecl::class.java).toList(),
                    "table group"
                )
            }
        }
    }

    private fun reportDuplicates(
        holder: ProblemsHolder,
        elements: List<DBMLNamedElement>,
        label: String
    ) {
        elements
            .groupBy { it.name }
            .filterKeys { !it.isNullOrBlank() }
            .values
            .filter { it.size > 1 }
            .forEach { duplicates ->
                duplicates.forEach { element ->
                    holder.registerProblem(
                        element.nameIdentifier ?: element,
                        "Duplicate $label name '${element.name}'"
                    )
                }
            }
    }
}
