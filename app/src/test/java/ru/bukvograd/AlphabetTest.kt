// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd
import java.io.File
import org.junit.Test
import org.junit.Assert.*

class AlphabetTest {
    private val dir=File("src/main/assets")
    private val game=Course(File(dir,"course.json").readText()){File(dir,it).isFile}
    @Test fun allCardsAndLetters(){
        assertEquals("АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ",game.alphabet.joinToString(""){game.labels.getValue(it)})
        assertEquals(109,game.pictures.size)
        val album=PictureAlbum(game)
        val seen=mutableSetOf<String>()
        repeat(3){
            repeat(11){
                seen.add(album.sound)
                album.browseGrid(1,false)
            }
            album.browseGrid(1,true)
        }
        assertEquals(game.alphabet.toSet(),seen)
        assertEquals("a",album.sound)
        assertTrue(game.groups.getValue("hard").all{game.labels.getValue(it).indexOf("Ъ")>0})
        assertTrue(game.groups.getValue("soft").all{game.labels.getValue(it).endsWith("Ь")})
    }
    @Test fun allChaptersAndAnswers(){
        val observed=mutableSetOf<String>()
        val syllables=mutableSetOf<String>()
        val words=mutableSetOf<String>()
        for(chapter in 0..7)for(seed in 1L..40L)for(pass in 0..5){
            val run=chapter+1+8*pass
            val route=game.lesson(seed,run=run,chapter=chapter)
            assertEquals(22,route.size)
            assertEquals(game.chapters[chapter].toSet(),route.filter{it.kind=="wake"}.map{it.sound}.toSet())
            val letters=mutableSetOf<String>()
            for(s in route){
                assertEquals(1,s.options.count{it==s.target})
                assertTrue(s.options.size in 1..3 && s.options.distinct()==s.options)
                assertTrue(File(dir,"voice/"+s.cue+".wav").isFile)
                when(s.kind){
                    "wake"->{letters.add(s.target);observed+=s.target;assertEquals(3,s.examples.distinct().size)}
                    "hunt"->{
                        val ch=game.labels.getValue(s.sound)
                        assertTrue(s.sound in letters)
                        assertEquals(listOf(s.target),s.options.filter{
                            if(s.inWord)ch in game.labels.getValue(it) else game.labels.getValue(it).startsWith(ch)
                        })
                    }
                    "initial","balloon"->{
                        assertTrue(letters.containsAll(s.options) && s.options.size>=2)
                        if(s.kind=="initial")assertTrue(s.picture in game.groups.getValue(s.sound))
                    }
                    else->{
                        (if(s.kind=="train")syllables else words).add(s.result)
                        assertEquals(listOf(s.target),s.options.filter{game.labels.getValue(s.first)+game.labels.getValue(it)==game.labels[s.result]})
                    }
                }
            }
        }
        assertEquals(33,observed.size)
        assertTrue(syllables.size>=30 && words.size>=35)
    }
    @Test fun everyReviewCanTravelBetweenLessons(){
        for(source in 0..7)for(pass in 0..6){
            val run=source+1+8*pass
            val base=game.lesson(427,run=run,chapter=source)
            val difficult=base.filter{it.kind!="wake"}.distinctBy{it.topic}
            for(group in difficult.chunked(3)){
                val queue=group.map{it.template}
                for(destination in 0..7){
                    val route=game.lesson(427,queue,run+1,chapter=destination)
                    assertEquals(22+group.size,route.size)
                    assertEquals(route,game.lesson(427,queue,run+1,chapter=destination))
                    assertEquals(route.take(22),game.lesson(427,run=run+1,chapter=destination))
                    for(s in route.drop(22)){
                        assertTrue(s.review && s.options.size>=2 && s.target in s.options)
                        val same=route.take(22).firstOrNull{it.topic==s.topic}?:continue
                        if(s.kind=="hunt")assertNotEquals(same.target,s.target)
                        assertNotEquals(same.options.indexOf(same.target),s.options.indexOf(s.target))
                    }
                }
            }
        }
    }
    @Test fun firstLessonOfEveryChapterCanBeResumed(){
        for(chapter in 0..7){
            val route=game.lesson(119,chapter=chapter)
            val first=route.first{it.kind=="hunt"}
            val wrong=Round(first,position=first.options.indexOfFirst{it!=first.target}).error()
            val rebuilt=game.lesson(119,chapter=chapter)[route.indexOf(first)]
            assertEquals(wrong,Round(rebuilt,wrong.removed,wrong.level,wrong.errors,wrong.position))
            assertTrue(wrong.assist(4).correct)
        }
    }
}
