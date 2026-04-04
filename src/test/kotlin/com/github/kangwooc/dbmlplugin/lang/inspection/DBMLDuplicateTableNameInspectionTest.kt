package com.github.kangwooc.dbmlplugin.lang.inspection

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class DBMLDuplicateTableNameInspectionTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(DBMLDuplicateTableNameInspection())
    }

    fun `test reports duplicate table names`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table <warning descr="Duplicate table name 'users'">users</warning> {
                  id int [pk]
                }

                Table <warning descr="Duplicate table name 'users'">users</warning> {
                  id int [pk]
                }
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test allows unique table names`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Table users {
                  id int [pk]
                }

                Table posts {
                  id int [pk]
                }
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }

    fun `test reports duplicate enum tablegroup and project names`() {
        myFixture.configureByText(
            "sample.dbml",
            """
                Enum <warning descr="Duplicate enum name 'status'">status</warning> {
                  active
                }

                Enum <warning descr="Duplicate enum name 'status'">status</warning> {
                  inactive
                }

                Project <warning descr="Duplicate project name 'commerce'">commerce</warning> {
                  database_type: 'PostgreSQL'
                }

                Project <warning descr="Duplicate project name 'commerce'">commerce</warning> {
                  database_type: 'MySQL'
                }

                TableGroup <warning descr="Duplicate table group name 'ops'">ops</warning> {
                  users
                }

                TableGroup <warning descr="Duplicate table group name 'ops'">ops</warning> {
                  posts
                }
            """.trimIndent()
        )

        myFixture.checkHighlighting()
    }
}
