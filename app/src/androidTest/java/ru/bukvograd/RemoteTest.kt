// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import kotlin.random.Random

class RemoteTest {
    @Test fun remote(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val intent=Intent(context, MainActivity::class.java).putExtra("qaMemory",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val rng=Random(1701)
        val last=ArrayDeque<Int>()
        ActivityScenario.launch<MainActivity>(intent).use { scenario->
            lateinit var activity:MainActivity
            val instrumentation=InstrumentationRegistry.getInstrumentation()
            scenario.onActivity { activity=it }
            var loaded=false
            for(i in 1..160){
                instrumentation.runOnMainSync { loaded=activity.ready }
                if(loaded)break
                Thread.sleep(100)
            }
            check(loaded)
            repeat(100){batch->
                instrumentation.runOnMainSync {
                    val a=activity
                    a.job?.cancel()
                    a.cp=Checkpoint(run=batch+1,idx=listOf(0,2,3,7,11,16,19,21)[batch%8])
                    a.restore()
                    a.mode=Mode.PLAY
                    repeat(100){
                        // Leave intentional exits to ReportTest. Return to the game from the main menu.
                        val key=if(a.mode==Mode.HOME){if(a.menu==0)23 else 19}else when(rng.nextInt(100)){
                            0->if(a.mode==Mode.HOME)23 else 4
                            in 1..5->23
                            else->19+rng.nextInt(4)
                        }
                        if(last.size>=50)last.removeFirst()
                        last.add(key)
                        if(key==4)a.onBackPressedDispatcher.onBackPressed()
                        else for(action in 0..1)a.dispatchKeyEvent(KeyEvent(action,key))
                        check(a.round.selected in a.round.items && a.round.step.target in a.round.items && !a.isFinishing){
                            "batch=$batch mode=${a.mode} keys=$last"
                        }
                    }
                    if(a.mode !in listOf(Mode.HOME,Mode.PAUSE))a.back()
                    if(a.mode==Mode.PAUSE)a.back()
                    check(a.mode==Mode.HOME)
                }
                Thread.sleep(25)
            }
        }
    }
}


