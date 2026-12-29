// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class FeedbackTest {
    @Test fun replayAndInterruptedAnswer() {
        val inst=InstrumentationRegistry.getInstrumentation()
        val intent=Intent(inst.targetContext,MainActivity::class.java).putExtra("qaMemory",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            lateinit var game:MainActivity
            scenario.onActivity { game=it }
            fun until(block:()->Boolean) {
                repeat(160){
                    var ok=false
                    inst.runOnMainSync {ok=block()}
                    if(ok)return
                    Thread.sleep(100)
                }
                error("Timeout, mode=${game.mode} index=${game.cp.idx}")
            }
            fun press(code:Int){ game.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code)) }
            until { game.ready }
            inst.runOnMainSync {
                game.cp=Checkpoint(idx=21,seed=42L)
                game.family=Family(volume=0,cap=1)
                game.restore()
                press(23)
            }
            until {game.mode==Mode.PLAY}
            inst.runOnMainSync {
                check(game.round.prompt(true,0,false)=="mama")
                if(!game.round.correct)press(22)
                val before=game.round
                press(19)
                check(game.replaying)
                press(19)
                check(game.round==before && game.round.outcome=="first")
                press(23)
                check(game.cp.accepted && game.mode==Mode.SUCCESS)
                game.back()
                check(game.mode==Mode.PAUSE)
                press(23)
                check(game.mode==Mode.SUCCESS)
                game.back()
                press(22);press(23)
                check(game.mode==Mode.HOME && game.cp.accepted)
                press(23)
                check(game.mode==Mode.SUCCESS)
            }
            until {game.mode==Mode.WIN}
            until {game.results.size==1}
            inst.runOnMainSync {
                check(game.cp.stars==1 && game.family.count==1 && !game.cp.accepted)
                check(game.results.single().outcome=="first")
            }
            for(i in 0..100){
                if(game.dao.read()?.stars==1)break
                Thread.sleep(25)
            }
            check(game.dao.read()==game.cp && game.dao.family()==game.family)
            check(game.dao.results(1)==game.results)
        }
    }
}
