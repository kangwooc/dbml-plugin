package com.github.kangwooc.dbmlplugin.lang.reference

import com.github.kangwooc.dbmlplugin.lang.psi.DBMLElementFactory
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTokenTypes
import com.intellij.openapi.util.TextRange
import com.intellij.psi.*
import com.intellij.psi.util.PsiTreeUtil

class DBMLTableReference(element: PsiElement, textRange: TextRange) : 
    PsiReferenceBase<PsiElement>(element, textRange), PsiPolyVariantReference {

    private val tableName: String = element.text.substring(textRange.startOffset, textRange.endOffset)

    override fun resolve(): PsiElement? {
        val results = multiResolve(false)
        return if (results.size == 1) results[0].element else null
    }

    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> {
        val file = currentFile()
        val tables = PsiTreeUtil.findChildrenOfType(file, DBMLTableDecl::class.java)
        
        return tables
            .filter { it.name == tableName }
            .map { PsiElementResolveResult(it) }
            .toTypedArray()
    }

    override fun getVariants(): Array<Any> {
        val file = currentFile()
        val tables = PsiTreeUtil.findChildrenOfType(file, DBMLTableDecl::class.java)
        
        return tables
            .mapNotNull { it.name }
            .distinct()
            .toTypedArray()
    }

    override fun handleElementRename(newElementName: String): PsiElement {
        val identifierNode = element.node.findChildByType(DBMLTokenTypes.IDENTIFIER) ?: return element
        return DBMLElementFactory.replaceIdentifier(element, identifierNode, newElementName)
    }

    private fun currentFile(): PsiFile {
        val containingFile = element.containingFile
        val virtualFile = containingFile.virtualFile ?: return containingFile
        return PsiManager.getInstance(element.project).findFile(virtualFile) ?: containingFile
    }
}
