// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

/** A separate, non-scoring cursor. No checkpoint or lesson is mutated by browsing. */
class PictureAlbum(course:Course){
    val letters=course.alphabet
    private val pages=letters.map { id->
        course.groups.getValue(id).sortedWith(
            compareBy<String>{course.labels.getValue(it).length}.thenBy{course.labels.getValue(it)}
        )
    }
    var page=0
        private set
    var index=0
        private set
    val sound get()=letters[page]
    val cards get()=pages[page]
    val word get()=cards[index]

    fun move(dir:Int,vertical:Boolean){
        require(dir==-1 || dir==1)
        if(vertical){
            page=Math.floorMod(page+dir,letters.size)
            index=0
        }else index=Math.floorMod(index+dir,cards.size)
    }
    fun browseGrid(dir:Int,vertical:Boolean){
        val columns=11
        val row=page/columns
        val col=page%columns
        page=if(vertical)Math.floorMod(page+dir*columns,letters.size)
            else row*columns+Math.floorMod(col+dir,columns)
        index=0
    }
    fun reset(){ page=0;index=0 }
    fun narration(withSound:Boolean)=if(withSound)listOf(letterVoice(sound),word) else listOf(word)
    companion object {
        const val SETTLE_MS=160L
        const val REPEAT_MS=12_000L
    }
}
