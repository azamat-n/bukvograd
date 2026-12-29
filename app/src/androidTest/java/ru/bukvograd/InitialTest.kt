// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class InitialTest {
    @Test fun missingLetterSurvivesRetryAndPause(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val intent=Intent(inst.targetContext,MainActivity::class.java).putExtra("qaMemory",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use { scenario->
            lateinit var game:MainActivity
            scenario.onActivity { game=it }
            fun until(block:()->Boolean){
                repeat(180){
                    var ok=false
                    scenario.onActivity {ok=block()}
                    if(ok)return
                    Thread.sleep(100)
                }
                error("Timeout in "+game.mode)
            }
            fun key(code:Int){ game.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code)) }
            until { game.ready }
            inst.runOnMainSync {
                game.cp=Checkpoint(idx=15,seed=5L)
                game.restore()
                key(23)
            }
            until {game.mode==Mode.PLAY}
            val step=game.round.step
            inst.runOnMainSync {
                check(step.kind=="initial" && step.target=="s")
                check(game.course.labels.getValue(step.picture).startsWith("С"))
                if(game.round.correct)key(22)
                val before=game.round
                key(19)
                check(game.replaying && before==game.round)
                key(23)
                check(game.mode==Mode.WRONG && game.round.errors==1)
                check(game.round.prompt(false,0,false)=="s")
                game.back()
                game.restore()
                check(game.round.step==step && game.round.items.size==2)
                key(23)
            }
            until {game.mode==Mode.PLAY}
            inst.runOnMainSync {
                if(!game.round.correct)key(22)
                key(23)
                check(game.mode==Mode.SUCCESS && game.cp.accepted)
                game.back()
                key(23)
                check(game.mode==Mode.SUCCESS && game.round.step==step)
            }
            until { game.cp.idx==16 }
            inst.runOnMainSync {
                check(game.steps.last().review && game.steps.last().topic==step.topic)
                check(game.steps.last().picture!=step.picture)
                check(game.results.single().outcome=="help")
            }
        }
    }
}
