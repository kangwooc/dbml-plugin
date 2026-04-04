package com.github.kangwooc.dbmlplugin.lang.reference

import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableDecl
import com.github.kangwooc.dbmlplugin.lang.psi.DBMLTableRef
import com.intellij.psi.PsiReference
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class DBMLReferenceTest : BasePlatformTestCase() {

    fun `test table reference resolves to table declaration`() {
        myFixture.configureByText("test.dbml", """
            Table users {
              id int [pk]
            }
            
            Table posts {
              user_id int
            }
            
            Ref: posts.user_id > <caret>users.id
        """.trimIndent())

        val reference = referenceAtCaret()
        assertNotNull("Should resolve reference at caret", reference)

        val resolved = reference!!.resolve()
        assertNotNull("Reference should resolve", resolved)

        val table = if (resolved is DBMLTableDecl) resolved else
            PsiTreeUtil.getParentOfType(resolved, DBMLTableDecl::class.java)
        assertNotNull("Should resolve to a table", table)
        assertEquals("Should resolve to users table", "users", table?.name)
    }

    fun `test inline table reference resolves to table declaration`() {
        myFixture.configureByText("test.dbml", """
            Table users {
              id int [pk]
            }

            Table posts {
              user_id int [ref: > <caret>users.id]
            }
        """.trimIndent())

        val reference = referenceAtCaret()
        assertNotNull("Should resolve inline reference at caret", reference)

        val resolved = reference!!.resolve()
        assertNotNull("Inline reference should resolve", resolved)

        val table = if (resolved is DBMLTableDecl) resolved else
            PsiTreeUtil.getParentOfType(resolved, DBMLTableDecl::class.java)
        assertNotNull("Should resolve inline reference to a table", table)
        assertEquals("Should resolve to users table", "users", table?.name)
    }

    fun `test table reference provides variants`() {
        myFixture.configureByText("test.dbml", """
            Table users {
              id int [pk]
            }
            
            Table posts {
              id int [pk]
            }
            
            Table products {
              id int [pk]
            }
            
            Ref: posts.id > <caret>
        """.trimIndent())

        val variants = myFixture.completeBasic()
        assertNotNull("Completion should return variants", variants)
    }

    fun `test multiple tables with same reference`() {
        myFixture.configureByText("test.dbml", """
            Table users {
              id int [pk]
              name varchar
            }
            
            Table orders {
              id int [pk]
              user_id int
            }
            
            Table reviews {
              id int [pk]
              user_id int
            }
            
            Ref: orders.user_id > users.id
            Ref: reviews.user_id > <caret>users.id
        """.trimIndent())

        val reference = referenceAtCaret()
        assertNotNull("Should find reference at caret", reference)

        val resolved = reference!!.resolve()
        assertNotNull("Reference should resolve", resolved)

        val table = if (resolved is DBMLTableDecl) resolved else
            PsiTreeUtil.getParentOfType(resolved, DBMLTableDecl::class.java)
        assertEquals("Should resolve to users table", "users", table?.name)
    }

    fun `test reference to non-existent table returns null`() {
        myFixture.configureByText("test.dbml", """
            Table users {
              id int [pk]
            }
            
            Ref: posts.user_id > <caret>nonexistent.id
        """.trimIndent())

        val reference = referenceAtCaret()
        assertNotNull("Should find reference at caret", reference)
        assertNull("Reference to non-existent table should not resolve", reference!!.resolve())
    }

    private fun referenceAtCaret(): PsiReference? {
        val leaf = myFixture.file.findElementAt(myFixture.caretOffset) ?: return null
        return PsiTreeUtil.getParentOfType(leaf, DBMLTableRef::class.java)?.reference ?: leaf.reference
    }
}
