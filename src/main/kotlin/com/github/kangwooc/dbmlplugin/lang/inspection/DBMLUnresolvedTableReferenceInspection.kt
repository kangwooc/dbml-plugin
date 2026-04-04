package com.github.kangwooc.dbmlplugin.lang.inspection

import com.github.kangwooc.dbmlplugin.lang.psi.DBMLColumnAttrList
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLColumnDef
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLColumnType
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLRefDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableRef
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTokenTypes
import com.intellij.codeInsight.FileModificationService
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiPolyVariantReference
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.FileContentUtilCore

class DBMLUnresolvedTableReferenceInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                if (element !is DBMLTableRef) return

                val reference = element.reference
                val unresolved = when (reference) {
                    is PsiPolyVariantReference -> reference.multiResolve(false).isEmpty()
                    else -> reference.resolve() == null
                }

                if (unresolved) {
                    holder.registerProblem(
                        element,
                        "Unknown table reference '${element.text}'",
                        CreateMissingTableQuickFix(element.text)
                    )
                }
            }
        }
    }

    private class CreateMissingTableQuickFix(
        private val tableName: String
    ) : LocalQuickFix {
        override fun getFamilyName(): String = "Create missing DBML table"

        override fun getName(): String = "Create table '$tableName'"

        override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
            val targetRef = descriptor.psiElement as? DBMLTableRef ?: return
            val context = MissingTableContext.from(targetRef)
            val file = targetRef.containingFile ?: return
            if (!FileModificationService.getInstance().prepareFileForWrite(file)) return
            val psiDocumentManager = PsiDocumentManager.getInstance(project)
            val document = psiDocumentManager.getDocument(file) ?: return

            WriteCommandAction.runWriteCommandAction(project, name, null, Runnable {
                val caretOffset = insertTableStub(document, context)
                psiDocumentManager.doPostponedOperationsAndUnblockDocument(document)
                psiDocumentManager.commitDocument(document)
                psiDocumentManager.commitAllDocuments()
                file.virtualFile?.let { virtualFile ->
                    FileContentUtilCore.reparseFiles(virtualFile)
                }
                moveCaretToEditablePosition(project, document, caretOffset)
            }, file)
        }

        private fun insertTableStub(document: Document, context: MissingTableContext): Int {
            val (text, caretOffset) = context.insertionText(document)
            document.insertString(context.insertOffset, text)
            return context.insertOffset + caretOffset
        }

        private fun moveCaretToEditablePosition(project: Project, document: Document, caretOffset: Int) {
            val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
            if (editor.document !== document) {
                return
            }
            editor.caretModel.moveToOffset(caretOffset)
            editor.selectionModel.removeSelection()
            editor.scrollingModel.scrollToCaret(com.intellij.openapi.editor.ScrollType.CENTER)
        }

        private data class MissingTableContext(
            val tableName: String,
            val targetColumnName: String,
            val inferredColumnType: String?,
            val insertOffset: Int,
            val placement: Placement
        ) {
            fun insertionText(document: Document): Pair<String, Int> {
                val caretMarker = "__DBML_CARET__"
                val stub = buildString {
                    append("Table ")
                    append(tableName)
                    append(" {\n  ")
                    append(targetColumnName)
                    append(' ')
                    append(inferredColumnType ?: "int")
                    if (targetColumnName == "id") {
                        append(" [pk]")
                    }
                    append("\n  ")
                    append(caretMarker)
                    append("\n}")
                }

                val rawText = when (placement) {
                    Placement.AFTER_TABLE -> "\n\n$stub"
                    Placement.BEFORE_REF -> "$stub\n\n"
                    Placement.END_OF_FILE -> {
                        val text = document.charsSequence.toString()
                        val needsSeparator = document.textLength > 0 && !text.endsWith("\n\n")
                        buildString {
                            if (needsSeparator) {
                                if (text.endsWith('\n')) append('\n') else append("\n\n")
                            }
                            append(stub)
                        }
                    }
                }
                val caretOffset = rawText.indexOf(caretMarker)
                return rawText.replace(caretMarker, "") to caretOffset
            }

            companion object {
                fun from(targetRef: DBMLTableRef): MissingTableContext {
                    val targetColumnName = targetColumnName(targetRef) ?: "id"
                    val inferredColumnType = inferColumnType(targetRef)
                    val inlineTable = PsiTreeUtil.getParentOfType(targetRef, DBMLColumnAttrList::class.java)
                        ?.let { PsiTreeUtil.getParentOfType(it, DBMLTableDecl::class.java) }
                    if (inlineTable != null) {
                        return MissingTableContext(
                            tableName = targetRef.text,
                            targetColumnName = targetColumnName,
                            inferredColumnType = inferredColumnType,
                            insertOffset = inlineTable.textRange.endOffset,
                            placement = Placement.AFTER_TABLE
                        )
                    }

                    val refDecl = PsiTreeUtil.getParentOfType(targetRef, DBMLRefDecl::class.java)
                    if (refDecl != null) {
                        return MissingTableContext(
                            tableName = targetRef.text,
                            targetColumnName = targetColumnName,
                            inferredColumnType = inferredColumnType,
                            insertOffset = refDecl.textRange.startOffset,
                            placement = Placement.BEFORE_REF
                        )
                    }

                    return MissingTableContext(
                        tableName = targetRef.text,
                        targetColumnName = targetColumnName,
                        inferredColumnType = inferredColumnType,
                        insertOffset = targetRef.containingFile.textLength,
                        placement = Placement.END_OF_FILE
                    )
                }

                private fun targetColumnName(targetRef: DBMLTableRef): String? {
                    val dot = nextSignificantSibling(targetRef) ?: return null
                    val column = nextSignificantSibling(dot) ?: return null
                    return if (dot.node?.elementType == DBMLTokenTypes.DOT && column.node?.elementType == DBMLTokenTypes.IDENTIFIER) {
                        column.text
                    } else {
                        null
                    }
                }

                private fun inferColumnType(targetRef: DBMLTableRef): String? {
                    val inlineColumn = PsiTreeUtil.getParentOfType(targetRef, DBMLColumnDef::class.java)
                    if (inlineColumn != null && PsiTreeUtil.getParentOfType(targetRef, DBMLColumnAttrList::class.java) != null) {
                        return PsiTreeUtil.findChildOfType(inlineColumn, DBMLColumnType::class.java)?.text
                    }

                    val refDecl = PsiTreeUtil.getParentOfType(targetRef, DBMLRefDecl::class.java) ?: return null
                    val tableRefs = PsiTreeUtil.findChildrenOfType(refDecl, DBMLTableRef::class.java).toList()
                    val targetIndex = tableRefs.indexOf(targetRef)
                    if (targetIndex <= 0) return null

                    val sourceTableRef = tableRefs[targetIndex - 1]
                    val sourceTable = sourceTableRef.reference.resolve() as? DBMLTableDecl ?: return null
                    val sourceColumnName = sourceColumnName(sourceTableRef) ?: return null
                    val sourceColumn = PsiTreeUtil.findChildrenOfType(sourceTable, DBMLColumnDef::class.java)
                        .firstOrNull { it.name == sourceColumnName }
                        ?: return null
                    return PsiTreeUtil.findChildOfType(sourceColumn, DBMLColumnType::class.java)?.text
                }

                private fun sourceColumnName(sourceTableRef: DBMLTableRef): String? {
                    val dot = nextSignificantSibling(sourceTableRef) ?: return null
                    val column = nextSignificantSibling(dot) ?: return null
                    return if (dot.node?.elementType == DBMLTokenTypes.DOT && column.node?.elementType == DBMLTokenTypes.IDENTIFIER) {
                        column.text
                    } else {
                        null
                    }
                }

                private fun nextSignificantSibling(element: PsiElement): PsiElement? {
                    var current = element.nextSibling
                    while (current != null && isTrivia(current.node?.elementType, current)) {
                        current = current.nextSibling
                    }
                    return current
                }

                private fun isTrivia(tokenType: IElementType?, element: PsiElement): Boolean {
                    return tokenType == TokenType.WHITE_SPACE || tokenType == DBMLTokenTypes.COMMENT || element is PsiComment
                }
            }
        }

        private enum class Placement {
            AFTER_TABLE,
            BEFORE_REF,
            END_OF_FILE
        }
    }
}
