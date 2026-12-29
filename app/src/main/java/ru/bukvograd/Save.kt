// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import androidx.room.*

@Entity
data class Checkpoint(@PrimaryKey val id:Int=1,val run:Int=1,val idx:Int=0,
    val removed:String="",val level:Int=0,val errors:Int=0,val pos:Int=0,val stars:Int=0,
    @ColumnInfo(defaultValue="0") val seed:Long=kotlin.random.Random.nextLong(),
    @ColumnInfo(defaultValue="''") val reviews:String="",
    @ColumnInfo(defaultValue="0") val accepted:Boolean=false,
    @ColumnInfo(defaultValue="0") val courseVersion:Int=3,
    @ColumnInfo(defaultValue="0") val chapter:Int=0,
    @ColumnInfo(defaultValue="0") val badges:Int=0)
@Entity(primaryKeys=["run","idx"])
data class Result(val run:Int,val idx:Int,val selected:String,val level:Int,val errors:Int,val outcome:String)
@Entity
data class Family(@PrimaryKey val id:Int=1,val volume:Int=100,val cap:Int=0,
    val day:String="",val count:Int=0){
    fun today(date:String)=if(day==date)count else 0
    fun blocked(date:String)=cap>0 && today(date)>=cap
    fun completed(date:String)=copy(day=date,count=today(date)+1)
}
@Dao
abstract class Progress {
    @Query("SELECT * FROM Checkpoint WHERE id=1") abstract fun read():Checkpoint?
    @Query("SELECT * FROM Result WHERE run=:run ORDER BY idx")
    abstract fun results(run:Int):List<Result>
    @Insert(onConflict=OnConflictStrategy.REPLACE) abstract fun save(row:Checkpoint)
    @Insert(onConflict=OnConflictStrategy.IGNORE) abstract fun add(row:Result):Long
    @Query("SELECT * FROM Family WHERE id=1") abstract fun family():Family?
    @Insert(onConflict=OnConflictStrategy.REPLACE) abstract fun updateFamily(value:Family)
    @Query("DELETE FROM Result") abstract fun clearResults()
    @Query("SELECT * FROM Checkpoint WHERE id>1") abstract fun bookmarks():List<Checkpoint>
    @Query("DELETE FROM Checkpoint WHERE id>1") abstract fun clearBookmarks()
    @Query("DELETE FROM Checkpoint WHERE id=:slot") abstract fun deleteSlot(slot:Int)
    @Query("SELECT COALESCE(MAX(run),0) FROM Result") abstract fun lastRun():Int
    @Transaction open fun switchLesson(suspended:Checkpoint?,next:Checkpoint){
        if(suspended!=null)save(suspended.copy(id=2+suspended.chapter))
        deleteSlot(2+next.chapter)
        save(next)
    }
    @Transaction open fun reset(next:Checkpoint){
        clearBookmarks()
        clearResults()
        save(next)
    }
    @Transaction open fun finish(row:Result,next:Checkpoint,family:Family?=null){
        if(add(row)!=-1L){
            save(next)
            if(family!=null)updateFamily(family)
        }
    }
}
@Database(entities=[Checkpoint::class,Result::class,Family::class],version=6,exportSchema=false)
abstract class GameDb:RoomDatabase(){abstract fun progress():Progress}


val lessonMigration=object:androidx.room.migration.Migration(1,2){
    override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN seed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN reviews TEXT NOT NULL DEFAULT ''")
        // The old 12-step index cannot identify a task in the new course.
        db.execSQL("UPDATE Checkpoint SET run=run+1,idx=0,removed='',level=0,errors=0,pos=0,seed=random()")
    }
}
val familyMigration=object:androidx.room.migration.Migration(2,3){
    override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE Family (id INTEGER NOT NULL PRIMARY KEY, volume INTEGER NOT NULL, cap INTEGER NOT NULL, day TEXT NOT NULL, count INTEGER NOT NULL)")
    }
}

// A correct answer survives Back, Home and process death during the spoken explanation.
val answerMigration=object:androidx.room.migration.Migration(3,4){
    override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN accepted INTEGER NOT NULL DEFAULT 0")
    }
}

// Keep the old route until its last star, including the last report and queued tasks.
val courseMigration=object:androidx.room.migration.Migration(4,5){
    override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN courseVersion INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE Checkpoint SET courseVersion=3 WHERE idx=0 AND accepted=0")
    }
}

val alphabetMigration=object:androidx.room.migration.Migration(5,6){
    override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN chapter INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Checkpoint ADD COLUMN badges INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE Checkpoint SET badges=1 WHERE stars>0")
    }
}
