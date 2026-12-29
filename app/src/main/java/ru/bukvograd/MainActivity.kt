// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.media.MediaPlayer
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.addCallback
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import kotlinx.coroutines.*
import kotlin.coroutines.resume

enum class Mode { INTRO, PLAY, WRONG, SUCCESS, PAUSE, HOME, GRID, ALBUM, WIN, MOUTH, REPORT, GATE, SETTINGS, RESET, INFO, PRIVACY }
class MainActivity:ComponentActivity(){
    lateinit var course:Course
    lateinit var scene:Scene
    lateinit var album:PictureAlbum
    private var albumHelpShown=false
    lateinit var round:Round
    lateinit var dao:Progress
    var cp=Checkpoint()
    var mode=Mode.HOME
    var family=Family()
    var date=java.time.LocalDate.now().toString()
    val samples by lazy { (listOf("a","u","m","o","s","join")+course.alphabet+course.readings).distinct() }
    var sample=0
    var factor=4
    var guess=10
    val finished get()=cp.idx==steps.size
    private val savedChapters=mutableMapOf<Int,Pair<Checkpoint,List<Result>>>()
    private var lastRun=1
    private var picked=-1
    val selectedChapter get()=if(picked>=0)picked else if(finished)(cp.chapter+1)%course.chapters.size else cp.chapter
    fun unfinished(chapter:Int)=if(chapter==cp.chapter)!finished && (cp.idx!=0 || cp.accepted)
        else savedChapters[chapter]?.first?.let{it.idx!=0 || it.accepted}?:false
    private fun startLesson(){
        date=java.time.LocalDate.now().toString()
        if(family.blocked(date)){
            if(!talking)audio { say("day") }
            return
        }
        val chosen=selectedChapter
        picked=-1
        if(finished || chosen!=cp.chapter){
            val old=cp.takeUnless{finished}
            val plan=if(finished)course.nextReviews(steps,results) else emptyList()
            if(old!=null)savedChapters[cp.chapter]=cp to results.toList()
            val resume=savedChapters.remove(chosen)
            results.clear()
            pausedQuestion=false
            if(resume!=null){
                val ids=resume.first.reviews.split(",").mapNotNull{it.toIntOrNull()}
                val linked=(ids+plan).distinctBy{course.template(it).topic}.take(3)
                cp=resume.first.copy(id=1,stars=cp.stars,badges=cp.badges,reviews=linked.joinToString(","))
                results.addAll(resume.second)
            }else{
                cp=Checkpoint(run=++lastRun,seed=cp.seed,stars=cp.stars,badges=cp.badges,
                    chapter=chosen,reviews=plan.joinToString(","))
            }
            restore()
            val next=cp
            storage.launch{dao.switchLesson(old,next)}
        }
        resumeStep()
    }
    private fun resumeStep(){
        // If a demonstration was interrupted, only the demonstration has to be replayed.
        enter(if(cp.accepted)Mode.SUCCESS else Mode.INTRO)
    }
    private fun settingsKey(code:Int,dir:Int){
        if(code==19 || code==20){
            menu=(menu+dir).coerceIn(0,6)
            return
        }
        when(menu){
            0->{
                family=family.copy(volume=if(dir==0)family.volume else (family.volume+dir*10).coerceIn(0,100))
                audio {say("nice")}
            }
            1->family=family.copy(cap=if(dir==0)(family.cap+1)%4 else (family.cap+dir).coerceIn(0,3))
            2->{
                sample=(sample+dir+samples.size)%samples.size
                audio {say(samples[sample])}
            }
            3->if(dir==0)enter(Mode.INFO)
            4->if(dir==0)enter(Mode.PRIVACY)
            5->if(dir==0)enter(Mode.RESET)
            6->if(dir==0)enter(Mode.HOME)
        }
        if(menu<2){
            val value=family
            storage.launch {dao.updateFamily(value)}
        }
    }
    var menu=0
    val results=mutableListOf<Result>()
    private var returnMode=Mode.PAUSE
    private var returnMenu=0
    lateinit var report:LessonReport
    private fun closeReport(){
        enter(returnMode)
        menu=returnMenu
    }
    var epoch=0L
    var clock=0L
    var hint=0
    var bump=0L
    var picture:String?=null
    var pictureSince=0L
    var attempted:Round?=null
        private set
    var replaying=false
        private set
    private var explainedReplay=false
    private var greeted=false
    private var pausedQuestion=false
    private var naming:String?=null
    private var lastNamed:String?=null
    private var lastNamedAt=0L
    private lateinit var mouthFrames:org.json.JSONObject
    private var poses=""
    private var startedAt=0L
    fun openMouth(time:Long):Boolean{
        if(!talking || family.volume==0 || time<startedAt)return false
        return poses.getOrNull(((time-startedAt)/80).toInt())=='1'
    }
    var readingCar=false
    var joining=false
    lateinit var steps:List<Step>
    private fun reviewIds()=cp.reviews.split(",").mapNotNull{it.toIntOrNull()}
    var talking=false
    var ready=false
    var player:MediaPlayer?=null
    var job:Job?=null
    companion object {
        // Keep writes from a closing Activity ahead of a relaunch in the same process.
        @OptIn(ExperimentalCoroutinesApi::class)
        private val io=Dispatchers.IO.limitedParallelism(1)
    }
    private var database:GameDb?=null
    private val storage=CoroutineScope(SupervisorJob()+io)
    val articulation by lazy {BuildConfig.DEBUG && intent.getBooleanExtra("mouth",false)}
    fun now()=SystemClock.uptimeMillis()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        WindowInsetsControllerCompat(window,window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        onBackPressedDispatcher.addCallback(this){if(ready) back() else finish()}
        lifecycleScope.launch {
            withContext(io){
                course=Course(assets.open("course.json").bufferedReader().use{it.readText()}){path->
                    runCatching { assets.open(path).close() }.isSuccess }
                mouthFrames=org.json.JSONObject(assets.open("speech.json").bufferedReader().use{it.readText()})
                album=PictureAlbum(course)
                scene=Scene(this@MainActivity)
                val db=if(BuildConfig.DEBUG && intent.getBooleanExtra("qaMemory",false)){
                    Room.inMemoryDatabaseBuilder(applicationContext,GameDb::class.java).build()
                }else Room.databaseBuilder(applicationContext,GameDb::class.java,"progress.db")
                    .addMigrations(lessonMigration,familyMigration,answerMigration,courseMigration,alphabetMigration).build()
                database=db
                dao=db.progress()
                cp=dao.read()?:Checkpoint().also{dao.save(it)}
                results.addAll(dao.results(cp.run))
                lastRun=maxOf(cp.run,dao.lastRun())
                for(bookmark in dao.bookmarks()){
                    savedChapters[bookmark.chapter]=bookmark to dao.results(bookmark.run)
                    lastRun=maxOf(lastRun,bookmark.run)
                }
                family=dao.family()?:Family()
            }
            restore()
            setContent {
                var frame by remember { mutableLongStateOf(0) }
                LaunchedEffect(Unit){
                    while(isActive) withFrameMillis {
                        val t=now()
                        // The projector has a modest GPU. Draw static menus only on change.
                        if(frame==0L || t-frame>=32 && (animated() || maxOf(bump,epoch)>=frame)){
                            frame=t
                            tick(t)
                        }
                    }
                }
                Canvas(Modifier.fillMaxSize()){drawIntoCanvas {scene.draw(it.nativeCanvas,frame,size.width,size.height)}}
            }
            ready=true
            if(hasWindowFocus()) enter(Mode.HOME)
        }
    }
    private fun animated()=when(mode){
        Mode.REPORT,Mode.INFO,Mode.PRIVACY,Mode.RESET,Mode.SETTINGS,Mode.GATE->false
        else->true
    }
    fun restore(){
        steps=course.lesson(cp.seed,reviewIds(),cp.run,cp.courseVersion,cp.chapter)
        val step=steps[cp.idx.coerceAtMost(steps.lastIndex)]
        // Version 0.1.1 replaces a single picture in the first position of the A deck.
        val removed=cp.removed.split(",").filter{it.isNotBlank()}.map {
            if(step.kind=="hunt" && it !in course.pictures) "a_iceberg" else it
        }.toSet()
        round=Round(step,removed,cp.level,cp.errors,cp.pos)
    }
    fun save(){
        val row=cp.copy(removed=round.removed.joinToString(","),level=round.level,errors=round.errors,pos=round.position)
        cp=row
        storage.launch {dao.save(row)}
    }
    suspend fun say(vararg ids:String){
        for(id in ids){
            // Muting must preserve timing for picture and syllable demonstrations.
            val p=MediaPlayer()
            player=p
            talking=true
            try {
                assets.openFd("voice/$id.wav").use{p.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                withTimeoutOrNull(12000){
                    suspendCancellableCoroutine<Unit>{cont->
                        p.setOnCompletionListener{if(cont.isActive)cont.resume(Unit)}
                        p.setOnErrorListener{_,_,_->if(cont.isActive)cont.resume(Unit);true}
                        p.setOnPreparedListener{
                            if(cont.isActive){
                                val gain=family.volume/100f
                                it.setVolume(gain,gain)
                                poses=mouthFrames.optString(id)
                                startedAt=now()
                                it.start()
                                if(BuildConfig.DEBUG) Log.d("PictureVoice","play=$id at=${now()}")
                            }
                        }
                        p.prepareAsync()
                    }
                }
            } catch(e:CancellationException){throw e}
            catch(e:Exception){Log.e("Bukvo","audio $id",e)}
            finally {
                p.release()
                if(player===p){player=null;talking=false;poses=""}
            }
        }
    }
    fun audio(block:suspend ()->Unit){
        job?.cancel()
        job=lifecycleScope.launch {block()}
    }
    private suspend fun questionVoice(){
        val step=round.step
        say(step.cue)
        when{
            step.kind=="initial"->say(step.picture)
            step.extended && step.kind in listOf("hunt","balloon")->say(letterVoice(step.sound))
            step.extended && step.result.isNotEmpty()->say(step.result)
        }
    }
    private fun repeatQuestion(){
        if(replaying)return
        clock=0
        if(hint<4)hint=0
        explainedReplay=true
        nextPictureAt=Long.MAX_VALUE
        audio {
            replaying=true
            try {
                questionVoice()
                schedulePicture(250)
            }finally{ replaying=false }
        }
    }
    private fun showPicture(id:String){
        picture=id
        pictureSince=now()
    }
    fun enter(next:Mode){
        if(next==Mode.PAUSE && (mode==Mode.PLAY || mode==Mode.WRONG))pausedQuestion=true
        val feedback=next==Mode.WRONG || next==Mode.SUCCESS
        val selection=(attempted ?: round).selected
        val finishWord=feedback && mode==Mode.PLAY && naming==selection
        date=java.time.LocalDate.now().toString()
        val backToAlbumButton=mode==Mode.GRID && next==Mode.HOME
        val fromPicture=mode==Mode.ALBUM
        mode=next;epoch=now();menu=if(backToAlbumButton)1 else 0
        nextPictureAt=Long.MAX_VALUE
        picture=null;readingCar=false;joining=false
        if(next!=Mode.WRONG)attempted=null
        val s=round.step
        if(BuildConfig.DEBUG && next==Mode.INTRO)Log.d("Lesson","idx=${cp.idx} kind=${s.kind} target=${s.target} options=${round.items.joinToString(",")} review=${s.review}")
        if(BuildConfig.DEBUG)Log.i("Bukvo","step=${cp.idx} mode=$mode focus=${round.selected} stars=${cp.stars}")
        // OK may arrive while the focus label is playing. That same coroutine
        // will continue with the feedback, without cutting the word in half.
        if(finishWord)return
        val named=feedback && lastNamed==selection && now()-lastNamedAt<900L
        if(next!=Mode.WRONG)lastNamed=null
        if(next==Mode.GRID){
            audio {
                if(!fromPicture)say("pickPage")
                say(letterVoice(album.sound))
            }
        }else if(next==Mode.ALBUM){
            readAlbum(withSound=true,opening=true)
        }else if(backToAlbumButton){
            job?.cancel()
        }else audio { narrate(next,named) }
    }
    // Only the most recently selected card speaks. Back, sleep and a new key cancel the timer.
    private fun readAlbum(withSound:Boolean,opening:Boolean=false,settle:Boolean=false){
        val ids=album.narration(withSound)
        val name=album.word
        audio {
            if(settle)delay(PictureAlbum.SETTLE_MS)
            if(family.volume==0)return@audio
            var start=now()
            for(id in ids)say(id)
            if(opening && !albumHelpShown){
                delay(240)
                say("albumHelp")
                albumHelpShown=true
            }
            while(currentCoroutineContext().isActive && mode==Mode.ALBUM){
                delay((start+PictureAlbum.REPEAT_MS-now()).coerceAtLeast(300L))
                start=now()
                say(name)
            }
        }
    }
    // Give the full instruction on first use. Later exercises keep the example and time to answer.
    private fun firstOfKind(step:Step)=steps.take(cp.idx).none { it.kind==step.kind }
    private suspend fun narrate(next:Mode,named:Boolean){
        val s=round.step
        when(next){
            Mode.INTRO -> {
                val resume=pausedQuestion
                pausedQuestion=false
                clock=0;hint=if(round.level>=4 && round.correct)4 else 0
                if(cp.idx==course.baseCount && !resume)say("review")
                if(s.kind=="hunt" && !resume){
                    if(!s.extended)when(steps.take(cp.idx).count{it.kind=="hunt"}){
                        0->say("look")
                        1->say("listen")
                    }
                    for(id in round.items){showPicture(id);say(id);delay(180)}
                    picture=null
                }
                if(s.kind=="wake") mode=Mode.PLAY
                if(s.kind=="train" && cp.idx==16 && !resume)say("demo")
                questionVoice()
                mode=Mode.PLAY;epoch=now();schedulePicture(180);if(BuildConfig.DEBUG)Log.i("Bukvo","ready="+cp.idx)
            }
            Mode.WRONG -> {
                val previous=checkNotNull(attempted)
                if(s.kind=="hunt"){
                    // Leave the selected object in place until its name has finished.
                    if(!named)say(previous.selected)
                    delay(maxOf(250L,1000L-(now()-epoch)))
                    attempted=null
                    say("goal",if(s.extended)letterVoice(s.sound) else s.sound)
                }else{
                    say(if(round.errors>1)"again2" else "again")
                    attempted=null
                    say(s.goal)
                }
                clock=0;hint=0
                mode=Mode.PLAY;epoch=now()
                schedulePicture(180)
                if(BuildConfig.DEBUG)Log.i("Bukvo","retry="+cp.idx)
            }
            Mode.SUCCESS -> {
                when(s.kind){
                    "wake" -> {
                        say(s.target)
                        if(s.extended){
                            when(s.target){
                                "soft"->say("exSoft")
                                "hard"->say("exHard")
                                "j"->say("exJ")
                                "y"->say("exY")
                                else->if(firstOfKind(s))say("notice")
                            }
                        }else if(firstOfKind(s))say("friends")
                        for(id in s.examples){
                            showPicture(id);say(id);delay(710)
                        }
                        picture=null
                        say("repeat",s.target);delay(1200)
                        if(s.target=="m" && articulation){enter(Mode.MOUTH);return}
                    }
                    "train","match" -> {
                        // A consonant name like "ка" must never be blended as a sound.
                        if(s.extended){
                            delay(420);readingCar=true;delay(430)
                        }else{
                            say(s.first);delay(300);readingCar=true;say(s.target)
                        }
                        if(!s.extended && !s.review && s.kind=="train" && firstOfKind(s))say("together")
                        joining=true;epoch=now()
                        if(s.result=="ma")say("join") else delay(430)
                        say(s.result)
                        if(!s.review && firstOfKind(s)) say("echo",s.result)
                        delay(1400)
                    }
                    "balloon" -> {
                        say(when(s.target){"u"->"nice2";"a"->"nice3";else->"nice4"})
                        if(!s.review && firstOfKind(s)) say("repeat")
                        say(s.target);delay(1000)
                    }
                    "initial" -> {
                        say("nice4",s.sound,s.picture)
                        if(!s.review && firstOfKind(s))say("another")
                        delay(1400)
                    }
                    "hunt" -> {
                        say(if(cp.idx%2==0)"nice3" else "nice")
                        say(s.sound,s.target)
                        if(!s.review && firstOfKind(s)) say("another")
                        delay(1400)
                    }
                }
                delay(380);advance()
            }
            Mode.MOUTH -> {say("m","repeat");delay(3000);advance()}
            Mode.WIN -> say("win")
            Mode.HOME -> when{
                family.blocked(date)->say("day")
                cp.idx==0 && !cp.accepted && !greeted->{greeted=true;say("intro","lessonPick")}
                !finished->say("home")
                else->Unit
            }
            Mode.PAUSE -> say("pause")
            else -> Unit
        }
    }
    fun advance(){
        val result=Result(cp.run,cp.idx,round.selected,round.level,round.errors,round.outcome)
        val reviews=course.queue(reviewIds(),cp.idx,round)
        val idx=cp.idx+1
        val end=idx==course.baseCount+reviews.size
        val row=Checkpoint(run=cp.run,chapter=cp.chapter,badges=if(end)cp.badges or (1 shl cp.chapter) else cp.badges,idx=idx,seed=cp.seed,courseVersion=cp.courseVersion,reviews=reviews.joinToString(","),
            stars=cp.stars+if(end)1 else 0)
        results.add(result)
        val updated=if(end)family.completed(java.time.LocalDate.now().toString()) else null
        if(updated!=null)family=updated
        storage.launch{dao.finish(result,row,updated)}
        cp=row;restore()
        enter(if(end)Mode.WIN else Mode.INTRO)
    }
    private var nextPictureAt=Long.MAX_VALUE

    private fun schedulePicture(delayMs:Long=0) {
        if(round.step.kind=="hunt") nextPictureAt=now()+delayMs
    }

    private fun announcePicture(time:Long) {
        val name=round.selected
        nextPictureAt=time+12_000L
        audio {
            naming=name
            try {say(name)} finally {naming=null}
            lastNamed=name
            lastNamedAt=now()
            if(mode==Mode.WRONG || mode==Mode.SUCCESS)narrate(mode,true)
        }
    }

    var previous=0L
    fun tick(time:Long){
        if(mode==Mode.HOME && time/1000!=previous/1000)date=java.time.LocalDate.now().toString()
        val delta=(time-previous).coerceIn(0,250)
        previous=time
        if(mode!=Mode.PLAY || talking)return
        if(round.step.kind=="hunt" && time>=nextPictureAt){
            announcePicture(time)
            return
        }
        if(hint==4)return
        clock+=delta
        val level=hintAt(clock)
        if(level>hint){
            hint=level
            val previousPicture=round.selected
            round=round.assist(level);save()
            if(previousPicture!=round.selected) schedulePicture()
            when(level){
                1->if(!explainedReplay && round.step.kind!="wake" && family.volume>0){
                    explainedReplay=true
                    audio {say("up")}
                }
                2->audio{questionVoice()}
                4->audio{say("hint")}
            }
        }
    }
    fun back(){
        when(mode){
            Mode.REPORT->closeReport()
            Mode.ALBUM->enter(Mode.GRID)
            Mode.GRID->enter(Mode.HOME)
            Mode.HOME,Mode.WIN->finish()
            Mode.SETTINGS,Mode.GATE->enter(Mode.HOME)
            Mode.RESET,Mode.INFO,Mode.PRIVACY->{val row=when(mode){Mode.RESET->5;Mode.PRIVACY->4;else->3};enter(Mode.SETTINGS);menu=row}
            Mode.PAUSE->enter(Mode.HOME)
            else->{
                save()
                enter(Mode.PAUSE)
            }
        }
    }
    fun key(dir:Int,code:Int=0){
        bump=now()
        when(mode){
            Mode.REPORT -> if(dir==0)closeReport()
            Mode.PAUSE -> if(dir==0){
                if(menu==0)resumeStep() else enter(Mode.HOME)
            }else menu=(menu+dir).coerceIn(0,1)
            Mode.HOME -> if(menu==0 && (code==21 || code==22)){
                if(!family.blocked(date)){
                    picked=Math.floorMod(selectedChapter+dir,course.chapters.size)
                    audio {
                        delay(220)
                        for(id in course.chapters[selectedChapter])say(letterVoice(id))
                    }
                }
            }else if(dir!=0){
                val old=menu
                menu=(menu+dir).coerceIn(0,3)
                if(old!=menu && old==1)job?.cancel()
                if(old!=menu && menu==1 && !family.blocked(date)){
                    audio {delay(PictureAlbum.SETTLE_MS);say("gridTitle")}
                }
            }else when(menu){
                0->startLesson()
                1->if(family.blocked(date))audio { say("day") } else enter(Mode.GRID)
                2->{factor=kotlin.random.Random.nextInt(4,9);guess=10;enter(Mode.GATE)}
                else->finish()
            }
            Mode.GRID->if(dir==0)enter(Mode.ALBUM) else{
                album.browseGrid(dir,code==19 || code==20)
                audio {delay(PictureAlbum.SETTLE_MS);say(letterVoice(album.sound))}
            }
            Mode.ALBUM->{
                val vertical=code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN
                if(dir!=0)album.move(dir,vertical)
                readAlbum(withSound=vertical || dir==0,settle=dir!=0)
            }
            Mode.GATE -> if(dir!=0)guess=(guess+dir).coerceIn(0,30)
                else if(guess==factor*3)enter(Mode.SETTINGS) else enter(Mode.HOME)
            Mode.SETTINGS -> settingsKey(code,dir)
            Mode.INFO,Mode.PRIVACY -> if(dir==0)back()
            Mode.RESET -> if(dir!=0)menu=(menu+dir).coerceIn(0,1)
                else if(menu==0)back() else {
                    val fresh=Checkpoint()
                    storage.launch {dao.reset(fresh)}
                    album.reset();albumHelpShown=false;lastRun=1;savedChapters.clear();picked=-1
                    explainedReplay=false;greeted=false;pausedQuestion=false
                    cp=fresh;results.clear();restore();enter(Mode.HOME)
                }
            Mode.WIN -> if(dir!=0)menu=(menu+dir).coerceIn(0,1)
                else if(now()-epoch>900){if(menu==0)finish() else enter(Mode.HOME)}
            Mode.PLAY -> if(code==KeyEvent.KEYCODE_DPAD_UP){
                repeatQuestion()
            }else if(dir!=0 && hint!=4){
                val old=round
                round=round.move(dir)
                if(old!=round){
                    clock=0
                    hint=0
                }
                if(round.step.kind=="hunt"){
                    if(old!=round){
                        job?.cancel()
                        schedulePicture(150)
                    }else if(nextPictureAt>now()+150) schedulePicture(12_000)
                }
            } else if(dir!=0) return else if(round.correct){
                cp=cp.copy(accepted=true)
                save()
                enter(Mode.SUCCESS)
            }else{
                attempted=round
                round=round.error()
                save()
                enter(Mode.WRONG)
            }
            else -> Unit
        }
    }
    override fun onKeyDown(keyCode:Int,e:KeyEvent):Boolean{
        val dir=when(e.keyCode){
            19,21 -> -1
            20,22 -> 1
            23,66,62,96,160 -> 0
            else -> return super.onKeyDown(keyCode,e)
        }
        if(ready && e.action==KeyEvent.ACTION_DOWN && e.repeatCount==0){
            if(e.keyCode==KeyEvent.KEYCODE_DPAD_UP && (mode==Mode.WIN || mode==Mode.PAUSE || (mode==Mode.HOME && finished && menu==0))){
                returnMode=mode
                returnMenu=menu
                report=course.report(steps,results)
                enter(Mode.REPORT)
            } else key(dir,e.keyCode)
        }
        return true
    }
    override fun onWindowFocusChanged(focus:Boolean){
        super.onWindowFocusChanged(focus)
        if(ready && focus && job==null)enter(mode)
    }
    override fun onPause(){
        if(ready){
            if(mode==Mode.REPORT)mode=returnMode
            when(mode){
                Mode.WIN,Mode.HOME->Unit
                Mode.ALBUM,Mode.GRID,Mode.GATE,Mode.SETTINGS,Mode.INFO,Mode.PRIVACY,Mode.RESET->mode=Mode.HOME
                else->{
                    if(mode==Mode.PLAY || mode==Mode.WRONG)pausedQuestion=true
                    save()
                    mode=Mode.PAUSE
                }
            }
            job?.cancel();job=null
        }
        super.onPause()
    }
    override fun onDestroy(){
        storage.launch {database?.close()}
        super.onDestroy()
    }
    override fun onResume(){
        super.onResume()
        if(ready && job==null) enter(mode)
    }
}






