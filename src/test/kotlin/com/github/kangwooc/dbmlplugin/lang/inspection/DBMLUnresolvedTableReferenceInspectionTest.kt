package com.github.kangwooc.dbmlplugin.lang.inspection

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class DBMLUnresolvedTableReferenceInspectionTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(DBMLUnresolvedTableReferenceInspection())
    }

    fun `test reports unresolved standalone table reference`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  user_id int
                }

                Ref: posts.user_id > <warning descr="Unknown table reference 'accounts'">accounts</warning>.id
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test reports unresolved inline table reference`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  user_id int [ref: > <warning descr="Unknown table reference 'accounts'">accounts</warning>.id]
                }
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test accepts resolved standalone and inline references`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  user_id int [ref: > users.id]
                }

                Ref: posts.user_id > users.id
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test quick fix creates missing table for unresolved standalone reference`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  user_id int
                }

                Ref: posts.user_id > acc<caret>ounts.id
            """.trimIndent()
        )

        val fix = findQuickFix("Create table 'accounts'")
        myFixture.launchAction(fix)
        PsiDocumentManager.getInstance(project).commitAllDocuments()

        myFixture.checkResult(
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  user_id int
                }

                Table accounts {
                  id int [pk]
                  
                }

                Ref: posts.user_id > accounts.id
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test quick fix infers target column and type for inline reference`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table posts {
                  user_id uuid [ref: > acc<caret>ounts.id]
                }
            """.trimIndent()
        )

        val fix = findQuickFix("Create table 'accounts'")
        myFixture.launchAction(fix)
        PsiDocumentManager.getInstance(project).commitAllDocuments()

        myFixture.checkResult(
            """
                Table posts {
                  user_id uuid [ref: > accounts.id]
                }

                Table accounts {
                  id uuid [pk]
                  
                }
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test quick fix moves caret to editable line inside created table`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table posts {
                  user_id uuid [ref: > acc<caret>ounts.id]
                }
            """.trimIndent()
        )

        val fix = findQuickFix("Create table 'accounts'")
        myFixture.launchAction(fix)
        PsiDocumentManager.getInstance(project).commitAllDocuments()

        val actual = insertCaretMarker(myFixture.editor.document.charsSequence, myFixture.editor.caretModel.offset)
        assertEquals(
            """
                Table posts {
                  user_id uuid [ref: > accounts.id]
                }

                Table accounts {
                  id uuid [pk]
                  <caret>
                }
            """.trimIndent(),
            actual
        )
    }

    private fun findQuickFix(name: String): IntentionAction {
        return myFixture.availableIntentions.firstOrNull { it.text == name }
            ?: error("Expected quick fix '$name' to be available")
    }

    private fun insertCaretMarker(text: CharSequence, caretOffset: Int): String {
        return buildString(text.length + 7) {
            append(text.subSequence(0, caretOffset))
            append("<caret>")
            append(text.subSequence(caretOffset, text.length))
        }
    }
}
