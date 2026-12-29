// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class ReportTest {
    @Test fun summaryAndNavigation(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val intent=Intent(inst.targetContext,MainActivity::class.java).putExtra("qaMemory",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use { scenario->
            lateinit var a:MainActivity
            scenario.onActivity { a=it }
            for(i in 1..160){
                var ready=false
                scenario.onActivity {ready=it.ready}
                if(ready)break
                Thread.sleep(100)
            }
            fun press(code:Int){a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code))}
            fun shot(name:String){
                Thread.sleep(700)
                if(InstrumentationRegistry.getArguments().getString("screens")=="yes"){
                    inst.uiAutomation.takeScreenshot().let { bmp->
                        inst.targetContext.openFileOutput(name,0).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
                        bmp.recycle()
                    }
                }
            }
            inst.runOnMainSync {
                check(a.ready && a.mode==Mode.HOME)
            }
            shot("home10.png")
            inst.runOnMainSync {
                press(20);press(20);press(23)
                check(a.mode==Mode.GATE)
                repeat(a.factor*3-10){press(22)}
                press(23)
                check(a.mode==Mode.SETTINGS)
                press(21);press(20);press(22)
                check(a.family.volume==90 && a.family.cap==1)
            }
            shot("settings10.png")
            inst.runOnMainSync {
                press(20);press(22);press(20);press(23)
                check(a.mode==Mode.INFO)
            }
            shot("info10.png")
            inst.runOnMainSync {
                a.back();press(20);press(23)
                check(a.mode==Mode.PRIVACY)
            }
            shot("privacy10.png")
            inst.runOnMainSync {
                a.back();a.back();press(23)
                a.back()
                press(22)
                press(19)
                check(a.mode==Mode.REPORT && a.report.rows.all { it.total==0 })
                a.back()
                check(a.mode==Mode.PAUSE && a.menu==1)
                repeat(25){ i->
                    val s=a.round.step
                    if(i==3){
                        a.mode=Mode.PLAY
                        a.clock=19999
                        a.hint=3
                        press(22)
                        check(a.clock==0L && a.hint==0)
                    }
                    a.round=Round(s,errors=if(i in listOf(3,8,17,23))1 else 0,position=s.options.indexOf(s.target))
                    a.advance()
                }
                check(a.mode==Mode.WIN && a.cp.stars==1)
            }
            shot("win10.png")
            inst.runOnMainSync {
                press(19)
                check(a.mode==Mode.REPORT)
                check(a.report.next==listOf("Буква М","Звук А"))
                check(a.report.rows.map{it.total}==listOf(6,5,3,3))
                check(a.report.rows.map{it.first}==listOf(5,4,2,3))
                check(a.report.rows.map{it.practice}==listOf("М","А","МУ",""))
                check(a.report.reviews.map{it.second}==listOf(true,false,true))
            }
            shot("report10.png")
            check(a.dao.results(1)==a.results)
            inst.runOnMainSync {
                press(23)
                check(a.mode==Mode.WIN && a.cp.stars==1)
                a.epoch-=1200
                press(22);press(23)
                check(a.mode==Mode.HOME)
                press(23)
                check(!a.isFinishing && a.mode==Mode.HOME && a.cp.stars==1)
                press(19);check(a.mode==Mode.REPORT);press(23);check(a.mode==Mode.HOME)
                press(20);press(20);press(23)
                repeat(a.factor*3-10){press(22)}
                press(23);press(20);press(21);a.back();press(23)
                check(a.results.isEmpty() && a.cp.run==2 && a.cp.idx==0)
                check(a.cp.reviews=="8,3" && a.steps.size==24)
                check(a.steps[22].kind=="balloon" && a.steps[23].kind=="hunt")
            }
            // Room writes run on the serial storage dispatcher.
            for(i in 1..100){
                if(a.dao.read()?.run==2)break
                Thread.sleep(25)
            }
            val saved=a.dao.read()!!
            check(saved.chapter==1 && saved.run==2 && saved.reviews=="8,3")
            inst.runOnMainSync {
                check(a.steps==a.course.lesson(saved.seed,saved.reviews.split(",").map { it.toInt() },saved.run,chapter=saved.chapter))
                repeat(24){
                    val s=a.round.step
                    a.round=Round(s,position=s.options.indexOf(s.target))
                    a.advance()
                }
                check(a.mode==Mode.WIN && a.cp.stars==2)
                press(19)
                check(a.report.next.isEmpty())
                press(23)
                a.epoch-=1200
                press(22);press(23)
                check(a.mode==Mode.HOME)
                press(23)
                check(a.cp.run==3 && a.steps.size==22 && a.cp.reviews.isEmpty())
                a.back();a.back()
                press(20);press(20);press(23)
                repeat(a.factor*3-10){press(22)}
                press(23);repeat(5){press(20)};press(23)
                check(a.mode==Mode.RESET && a.menu==0)
                press(23)
                check(a.mode==Mode.SETTINGS && a.cp.stars==2)
                press(23)
            }
            shot("reset10.png")
            inst.runOnMainSync {
                press(22);press(23)
                check(a.mode==Mode.HOME && a.cp.stars==0 && a.family.count==2)
            }
            for(i in 1..100){
                if(a.dao.read()?.run==1)break
                Thread.sleep(25)
            }
            check(a.dao.results(1).isEmpty() && a.dao.results(2).isEmpty())
            check(a.dao.family()==a.family && a.dao.read()==a.cp)
            inst.runOnMainSync {
                a.enter(Mode.WIN)
                a.epoch-=1200
                press(23)
                check(a.isFinishing)
            }
        }
    }
}
