// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class AlbumTest {
    @Test fun remoteBrowsingDoesNotMutateLesson(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val intent=Intent(inst.targetContext,MainActivity::class.java).putExtra("qaMemory",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use { scenario->
            lateinit var game:MainActivity
            scenario.onActivity { game=it }
            fun until(block:()->Boolean) {
                repeat(180){
                    var ok=false
                    scenario.onActivity { ok=block() }
                    if(ok)return
                    Thread.sleep(100)
                }
                error("Album timeout")
            }
            fun press(code:Int){
                for(action in 0..1)game.dispatchKeyEvent(KeyEvent(action,code))
            }
            until { game.ready }
            scenario.onActivity { a->
                a.cp=a.cp.copy(idx=7,stars=3,errors=1)
                a.restore()
                val saved=a.cp
                val round=a.round
                press(20);press(23);check(a.mode==Mode.GRID);press(23)
                check(a.mode==Mode.ALBUM && a.album.sound=="a")
                val first=a.album.word
                press(21);check(a.album.index==a.album.cards.lastIndex)
                press(22);check(a.album.word==first)
                press(19);check(a.album.sound=="ya" && a.album.index==0)
                val heard=mutableSetOf<String>()
                repeat(33){
                    press(20)
                    repeat(a.album.cards.size){
                        check(heard.add(a.album.word));press(22)
                    }
                }
                check(heard==a.course.groups.values.flatten().toSet())
                press(20);press(22);press(23)
                check(a.cp==saved && a.round==round && a.results.isEmpty())
            }
            until { game.talking }
            until { !game.talking }
            // No further key. The current word should play again after twelve seconds.
            until { game.talking }
            scenario.onActivity { a->
                a.back();check(a.mode==Mode.GRID);a.back()
                check(a.menu==1 && a.mode==Mode.HOME)
                check(a.cp.stars==3 && a.cp.idx==7 && a.cp.errors==1)
                a.family=a.family.copy(cap=1,count=1,day=a.date)
                press(23)
                check(a.mode==Mode.HOME)
            }
        }
    }
}
