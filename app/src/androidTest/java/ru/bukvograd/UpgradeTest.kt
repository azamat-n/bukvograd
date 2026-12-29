// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class UpgradeTest {
    @Test fun keepsHistoryAndRestoresReview() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val file="lesson-test-${System.nanoTime()}.db"
        val course=Course(ctx.assets.open("course.json").bufferedReader().use{it.readText()}) {
            name -> runCatching {ctx.assets.open(name).close()}.isSuccess
        }
        fun open()=Room.databaseBuilder(ctx,GameDb::class.java,file)
            .addMigrations(lessonMigration,familyMigration,answerMigration,courseMigration,alphabetMigration).build()
        fun <T> withDb(block:(GameDb)->T):T {
            val db=open()
            return try {block(db)} finally {db.close()}
        }
        try {
            ctx.openOrCreateDatabase(file,Context.MODE_PRIVATE,null).use { db->
                db.execSQL("""CREATE TABLE Checkpoint (id INTEGER NOT NULL PRIMARY KEY,
                    run INTEGER NOT NULL,idx INTEGER NOT NULL,removed TEXT NOT NULL,
                    level INTEGER NOT NULL,errors INTEGER NOT NULL,pos INTEGER NOT NULL,
                    stars INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE Result (run INTEGER NOT NULL,idx INTEGER NOT NULL,
                    selected TEXT NOT NULL,level INTEGER NOT NULL,errors INTEGER NOT NULL,
                    outcome TEXT NOT NULL, PRIMARY KEY(run,idx))""")
                db.execSQL("INSERT INTO Checkpoint VALUES(1,5,7,'mak',2,1,1,4)")
                db.execSQL("INSERT INTO Result VALUES(5,2,'a',0,0,'first')")
                db.version=1
            }
            val saved=withDb { db->
                val dao=db.progress()
                val row=dao.read()!!
                check(!row.accepted && row.stars==4 && row.idx==0 && row.run==6 && row.removed.isEmpty())
                db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM Result").use{
                    check(it.moveToFirst() && it.getInt(0)==1)
                }
                val next=row.copy(idx=22,reviews="3,17",pos=1,errors=1,level=2)
                dao.save(next)
                next
            }
            withDb { db->
                val restored=db.progress().read()!!
                check(saved==restored)
                val route=course.lesson(restored.seed,restored.reviews.split(",").map{it.toInt()})
                check(route[22].review && route[22].sound=="a")
                check(route[23].result=="mu")
                val target=route[22].options.indexOf(route[22].target)
                db.progress().save(restored.copy(pos=target,accepted=true))
            }
            withDb { db->
                val restored=db.progress().read()!!
                check(restored.accepted && restored.idx==22 && restored.stars==4)
                val end=restored.copy(idx=24,stars=5,accepted=false)
                val result=Result(6,23,"u",0,0,"first")
                db.progress().finish(result,end)
                db.progress().finish(result,end.copy(stars=6))
                check(db.progress().read()==end)
            }
        }finally{ctx.deleteDatabase(file)}
    }
}

