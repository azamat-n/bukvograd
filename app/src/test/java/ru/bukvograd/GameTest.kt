// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd
import java.io.File
import org.junit.Test
import org.junit.Assert.*
import kotlin.random.Random

class GameTest {
    val root=File("src/main/assets")
    val raw=File(root,"course.json").readText()
    val course=Course(raw){File(root,it).length()>0}
    val steps=course.lesson(1701)
    @Test fun coverage(){
        assertEquals(22,steps.size)
        assertEquals(109,course.pictures.size)
        assertEquals(listOf("ma","mu","so","au","som","mama"),steps.map{it.result}.filter{it.isNotBlank()})
        assertEquals(5,steps.count{it.kind=="wake"})
        assertEquals(2,steps.count{it.kind=="initial"})
        assertEquals(4,steps.count{it.kind=="balloon"})
        assertEquals(5,steps.count{it.kind=="hunt"})
        steps.forEach{
            val r=Round(it,position=it.options.indexOf(it.target))
            assertTrue(r.correct)
            assertEquals(if(it.kind=="wake")"shown" else "first",r.outcome)
        }
    }
    @Test fun shuffleAndRestore(){
        val sessions=(1L..500L).map{course.lesson(it)}
        steps.indices.forEach{i->
            val options=sessions.map{it[i].options.indexOf(it[i].target)}.toSet()
            assertEquals(steps[i].options.indices.toSet(),options)
        }
        sessions.forEach{session->
            val hunts=session.filter{it.kind=="hunt"}
            for((sound,pool) in course.introGroups){
                val tasks=hunts.filter{it.sound==sound}
                assertEquals(1,tasks.map{it.target}.distinct().size)
                tasks.forEach{assertEquals(listOf(it.target),it.options.filter{key->key in pool})}
            }
        }
        assertEquals(steps,course.lesson(1701))
        assertEquals(steps,course.lesson(1701,listOf(3,8,17)).take(22))
    }
    @Test fun retries(){
        var queue=emptyList<Int>()
        for(i in listOf(3,3,8,17,18)){
            queue=course.queue(queue,i,Round(steps[i]).assist(2))
        }
        assertEquals(listOf(3,8,17),queue)
        val session=course.lesson(1701,queue)
        assertEquals(25,session.size)
        session.drop(22).forEachIndexed{i,r->
            val original=steps[queue[i]]
            assertTrue(r.review)
            assertNotEquals(r.options.indexOf(r.target),original.options.indexOf(original.target))
            assertEquals(original.sound,r.sound)
            assertEquals(queue,course.queue(queue,22+i,Round(r).assist(4)))
        }
        assertEquals(2,session.filter{it.kind=="hunt"&&it.sound=="a"}.map{it.target}.distinct().size)
        val wrong=Round(steps[7],position=steps[7].options.indexOfFirst{it!=steps[7].target})
        assertEquals(listOf(7),course.queue(emptyList(),7,wrong.error()))
        assertTrue(course.queue(emptyList(),7,wrong.assist(1)).isEmpty())
    }
    @Test fun invalidCatalog(){
        for(bad in listOf(raw.replace("МАМА","МАК"),raw.replace("УТКА","МАК"),raw.replace("findu","missing"))){
            assertTrue(runCatching{Course(bad){File(root,it).exists()}}.isFailure)
        }
    }
    private fun answers(route:List<Step>,vararg difficult:Int)=route.mapIndexed { i,s->
        val r=Round(s,errors=if(i in difficult)1 else 0)
        Result(1,i,s.target,r.level,r.errors,r.outcome)
    }
    @Test fun spacedReviewPriority(){
        val route=course.lesson(51,listOf(3,8,17))
        val history=answers(route,3,8,17,18,23)
        assertEquals(listOf(8,27),course.nextReviews(route,history))
        assertEquals(listOf(8),course.nextReviews(route,answers(route,23)))
        assertEquals(listOf(17),course.nextReviews(route,answers(route,17)))
        assertTrue(course.nextReviews(route,answers(route)).isEmpty())
    }
    @Test fun distinctPractice(){
        val plan=course.nextReviews(steps,answers(steps,3,4,16))
        assertEquals(listOf(3,4),plan)
        assertEquals(plan,course.queue(plan,3,Round(steps[3]).assist(2)))
        val full=course.queue(plan,16,Round(steps[16]).assist(2))
        assertEquals(listOf(3,4,16),full)
        repeat(100){
            val route=course.lesson(it.toLong(),full)
            assertEquals(25,route.size)
            assertEquals(2,route.filter { s->s.kind=="hunt" && s.sound=="a" }.map { s->s.target }.distinct().size)
            assertTrue(course.nextReviews(route,answers(route)).isEmpty())
        }
    }
    @Test fun dailyLimit(){
        val f=Family(cap=2).completed("day1").completed("day1")
        assertTrue(f.blocked("day1"))
        assertFalse(f.blocked("day2"))
        assertFalse(f.copy(cap=0).blocked("day1"))
        assertEquals(1,f.completed("day2").count)
    }
    @Test fun pictureSet(){
        assertEquals(listOf("a_iceberg","arch","harp","primer","stork"),course.groups.getValue("a"))
        assertEquals("АЙСБЕРГ",course.labels["a_iceberg"])
        assertEquals(course.pictures.toSet(),root.listFiles()!!.filter{
            it.extension=="png" && !it.name.startsWith("tucha") && it.name!="town.png"
        }.map{it.nameWithoutExtension}.toSet())
    }
    @Test fun visualCuesMatchAudio(){
        for(s in steps){
            val r=Round(s)
            val prompt=r.prompt(true,0,false)
            when(s.kind){
                "hunt" -> {
                    assertEquals(s.sound,prompt)
                    assertEquals(s.sound,r.prompt(false,0,false))
                    assertTrue(course.labels.getValue(s.target).startsWith(course.labels.getValue(s.sound)))
                }
                "wake" -> assertNull(prompt)
                else -> {
                    assertEquals(if(s.kind=="balloon" || s.kind=="initial")s.target else s.result,prompt)
                    assertNull(r.prompt(false,0,false))
                    assertNull(r.prompt(false,1,false))
                    assertEquals(prompt,r.prompt(false,2,false))
                    assertEquals(prompt,r.prompt(false,0,true))
                    assertEquals(prompt,r.copy(errors=1).prompt(false,0,false))
                }
            }
        }
    }
    // Some voices include a LIST chunk before the PCM data. A fixed 44-byte header is unsafe.
    private fun samples(file: File):Int {
        val data=java.nio.ByteBuffer.wrap(file.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46464952,data.int) // RIFF
        assertEquals(file.length()-8,data.int.toLong())
        assertEquals(0x45564157,data.int) // WAVE
        var pcm=false
        while(data.remaining()>=8){
            val chunk=data.int
            val size=data.int
            assertTrue(size in 0..data.remaining())
            val next=data.position()+size+(size and 1)
            if(chunk==0x20746d66){ // fmt
                assertEquals(1,data.short.toInt())
                assertEquals(1,data.short.toInt())
                assertEquals(24000,data.int)
                assertEquals(48000,data.int)
                assertEquals(2,data.short.toInt())
                assertEquals(16,data.short.toInt())
                pcm=true
            }
            if(chunk==0x61746164){ // data
                assertTrue(pcm && size%2==0)
                return size/2
            }
            data.position(next)
        }
        error("No audio in "+file.name)
    }
    @Test fun importedVoiceMatchesArchive(){
        val clips=org.json.JSONObject(File("../tools/voice_manifest.json").readText()).getJSONObject("clips")
        val wavs=File(root,"voice").listFiles()!!.filter{it.extension=="wav"}
        assertEquals(280,clips.length())
        assertEquals(clips.keySet(),wavs.map{it.name}.toSet())
        for(file in wavs){
            val entry=clips.getJSONObject(file.name)
            val length=samples(file)
            assertEquals(entry.getInt("samples"),length)
            assertTrue(length in 2400 until 24000*12)
            val hash=java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString(""){"%02x".format(it)}
            assertEquals(file.name,entry.getString("sha256"),hash)
        }
    }
    @Test fun isolatedSoundsAndBlending(){
        val poses=org.json.JSONObject(File(root,"speech.json").readText())
        for((id,stop) in mapOf("huntm" to 31,"findm" to 21,"hunts" to 25,"finds" to 23)){
            val motion=poses.getString(id)
            assertTrue(motion.take(stop).contains('1'))
            assertTrue(motion.length>stop && motion.drop(stop).all{it=='0'})
        }
        val join=poses.getString("join")
        assertTrue(join.take(10).all{it=='0'} && join.drop(10).contains('1'))
        assertTrue(poses.getString("s").all{it=='0'})
    }
    @Test fun mouthFramesFollowAudio(){
        val poses=org.json.JSONObject(File(root,"speech.json").readText())
        val clips=File(root,"voice").listFiles()!!.filter{it.extension=="wav"}
        assertEquals(clips.size,poses.length())
        clips.forEach { wav->
            val frames=poses.getString(wav.nameWithoutExtension)
            assertTrue(frames.isNotEmpty() && frames.all{it=='0' || it=='1'})
            assertEquals((samples(wav)+1919)/1920,frames.length)
        }
        assertTrue(poses.getString("m").all{it=='0'})
        assertTrue(poses.getString("intro").contains("01"))
    }
    @Test fun variedSessions(){
        for(seed in 1L..80L){
            val lessons=(1..30).map{course.lesson(seed,run=it)}
            for(route in lessons){
                val shown=mutableSetOf<String>()
                val examples=mutableSetOf<String>()
                val used=mutableSetOf<String>()
                assertEquals(22,route.size)
                assertEquals(5,route.count{it.kind=="hunt"})
                assertEquals(2,route.count{it.kind=="initial"})
                for(s in route){
                    assertEquals(1,s.options.count{it==s.target})
                    assertEquals(s.options.distinct(),s.options)
                    when(s.kind){
                        "wake"->{
                            assertEquals(3,s.examples.distinct().size)
                            assertTrue(course.groups.getValue(s.sound).containsAll(s.examples))
                            shown+=s.sound
                            examples+=s.examples
                        }
                        "hunt"->{assertTrue(s.target in examples && used.add(s.target))}
                        "initial"->{
                            assertTrue(s.picture in examples && used.add(s.picture))
                            assertTrue(course.groups.getValue(s.sound).contains(s.picture))
                            assertTrue(shown.containsAll(s.options))
                        }
                        "balloon"->assertTrue(shown.containsAll(s.options))
                        else->assertEquals(course.labels.getValue(s.result),course.labels.getValue(s.first)+course.labels.getValue(s.target))
                    }
                }
            }
            lessons.windowed(5).forEach { cycle->
                assertEquals(course.introGroups.values.flatten().toSet(),cycle.flatten().filter{it.kind=="hunt"}.map{it.target}.toSet())
            }
            assertEquals(6,lessons.take(2).flatten().filter{it.kind=="train"}.map{it.result}.distinct().size)
            assertEquals(8,lessons.take(3).flatten().filter{it.kind=="match"}.map{it.result}.distinct().size)
            assertEquals(6,lessons.take(6).map{route->route.map{it.result}.toSet()}.distinct().size)
        }
    }
    @Test fun carryAbsentWordAndPicture(){
        val plan=course.nextReviews(steps,answers(steps,20,15))
        val next=course.lesson(1701,plan,2)
        assertEquals(24,next.size)
        assertTrue(next.take(22).none { it.result=="som" })
        assertEquals("som",next[22].result)
        assertEquals("initial",next[23].kind)
        assertEquals("s",next[23].sound)
        assertEquals(listOf(28),course.nextReviews(next,answers(next,22)))
        assertTrue(course.nextReviews(next,answers(next)).isEmpty())
        assertEquals(next,course.lesson(1701,plan,2))
    }
    @Test fun legacy(){
        val classic=course.lesson(1701,listOf(3,17),version=0)
        assertEquals(8,classic.take(22).count{it.kind=="hunt"})
        assertEquals("mama",classic[21].result)
        assertEquals("mu",classic.last().result)
        assertTrue(classic.none{it.kind=="initial" || it.sound=="s"})
        assertEquals(12,classic.flatMap{it.examples}.toSet().size)
        assertEquals(classic.take(22),course.lesson(1701,version=0))
    }
    @Test fun albumVisitsEveryPicture(){
        val album=PictureAlbum(course)
        val seen=mutableSetOf<String>()
        val route=course.lesson(51,listOf(3,8,17))
        assertEquals("stork",album.word)
        for(letter in course.alphabet){
            assertEquals(letter,album.sound)
            val first=album.word
            for(i in album.cards.indices){
                assertEquals(i,album.index)
                assertTrue(seen.add(album.word))
                assertTrue(album.word in course.groups.getValue(letter))
                assertEquals(listOf(letterVoice(letter),album.word),album.narration(true))
                assertEquals(listOf(album.word),album.narration(false))
                album.move(1,false)
            }
            assertEquals(first,album.word)
            album.move(1,true)
        }
        assertEquals(course.pictures.toSet(),seen)
        assertEquals("a",album.sound)
        assertEquals(route,course.lesson(51,listOf(3,8,17)))
    }
    @Test fun albumNavigationAndReset(){
        val album=PictureAlbum(course)
        album.move(-1,false)
        assertEquals(4,album.index)
        album.move(-1,true)
        assertEquals("ya",album.sound)
        assertEquals(0,album.index)
        val rng=Random(58)
        repeat(10000){
            album.move(if(rng.nextBoolean())1 else -1,rng.nextBoolean())
            assertTrue(course.labels.getValue(album.sound) in course.labels.getValue(album.word))
        }
        album.reset()
        assertEquals(0,album.page)
        assertEquals(0,album.index)
        assertTrue(PictureAlbum.REPEAT_MS in 10000L..15000L)
        assertTrue(PictureAlbum.SETTLE_MS in 100L..300L)
    }
    @Test fun albumHasEveryVoiceAndThumbnail(){
        val poses=org.json.JSONObject(File(root,"speech.json").readText())
        val book=PictureAlbum(course)
        for(id in book.letters+course.pictures+listOf("album","albumHelp")){
            assertTrue(File(root,"voice/$id.wav").length()>44L)
            assertTrue(poses.getString(id).isNotBlank())
        }
        book.letters.forEach { letter->
            assertEquals(if(letter in course.introGroups)5 else 3,course.groups.getValue(letter).size)
            course.groups.getValue(letter).forEach { assertTrue(File(root,"$it.png").length()>0) }
        }
    }
    @Test fun timing(){
        for(i in 1..4){
            assertEquals(i-1,hintAt(i*5000L-1))
            assertEquals(i,hintAt(i*5000L))
        }
        val r=Round(steps[7])
        assertEquals(2,r.assist(3).items.size)
        assertEquals("guided",r.assist(4).outcome)
        assertTrue(r.assist(4).correct)
    }
    @Test fun randomActions(){
        val rng=Random(1701)
        var r=Round(steps.first())
        repeat(10000){
            r=when(rng.nextInt(6)){
                0->r.move(-1)
                1->r.move(1)
                2->if(r.correct)Round(steps.random(rng)) else r.error()
                3->r.assist(rng.nextInt(1,5))
                4->r.copy()
                else->Round(steps.random(rng))
            }
            assertTrue(r.step.target in r.items && r.selected in r.items)
            assertTrue(r.assist(4).correct)
        }
    }
}
