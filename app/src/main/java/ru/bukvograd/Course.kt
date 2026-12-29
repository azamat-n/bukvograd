// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import org.json.JSONObject
import kotlin.random.Random

data class Step(
    val kind:String, val cue:String, val target:String, val options:List<String>,
    val first:String="", val result:String="", val sound:String=target,
    val review:Boolean=false, val template:Int=-1, val picture:String="",
    val examples:List<String> = emptyList()
)
// Visual prompt, explicit repetition and corrective feedback share the same target.
val Step.goal get()=result.ifEmpty { sound }
val Step.extended get()=template>=38
val Step.inWord get()=sound in setOf("j","y","soft","hard")
fun letterVoice(id:String)=when(id){"m"->"lettersM";"s"->"lettersS";else->id}
fun Round.prompt(muted:Boolean,autoHint:Int,correcting:Boolean):String? = when {
    step.kind=="wake" -> null
    step.kind=="hunt" || muted || autoHint>=2 || correcting || errors>0 -> step.goal
    else -> null
}

// A picture and its alternatives share a sound. A train is identified by its whole result.
val Step.topic get()=kind to goal

class Course(raw:String, available:(String)->Boolean) {
    val labels=mutableMapOf<String,String>()
    val pictures:List<String>
    val groups:Map<String,List<String>>
    val alphabet:List<String>
    val chapters:List<List<String>>
    val readings:List<String>
    val introGroups:Map<String,List<String>>
    private val pages:List<List<Int>>
    private val railSets:List<List<List<Int>>>
    private val templates:List<Step>
    private val classic:Map<String,List<String>>
    val baseCount=22
    fun template(id:Int)=templates[id]
    init {
        val data=JSONObject(raw)
        require(data.getInt("version")==4)
        fun strings(row:org.json.JSONArray)=List(row.length()){row.getString(it)}
        fun table(group:String):List<String>{
            val table=data.getJSONObject(group)
            return table.keys().asSequence().sorted().toList().onEach { key->
                require(labels.put(key,table.getString(key))==null)
                require(available("voice/$key.wav")) { "Нет записи $key" }
                if(group=="words") require(available("$key.png"))
            }
        }
        val all=table("letters")
        alphabet=strings(data.getJSONArray("alphabet"))
        require(alphabet.toSet()==all.toSet() && alphabet.joinToString(""){labels.getValue(it)}=="АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ")
        val classes=data.getJSONArray("chapters")
        chapters=List(classes.length()){strings(classes.getJSONArray(it))}
        require(chapters.size==8 && chapters.first().size==5 && chapters.drop(1).all{it.size==4})
        require(chapters.flatten().sorted()==all)
        val letters=chapters.first().sorted()
        readings=table("syllables")
        pictures=table("words")
        val membership=data.getJSONObject("groups")
        groups=alphabet.associateWith { id->
            strings(membership.getJSONArray(id)).sorted().also { deck->
                require(deck.size in 3..5 && deck.distinct()==deck)
                for(card in deck){
                    require(card in pictures)
                    val at=labels.getValue(card).indexOf(labels.getValue(id))
                    require(at>=0 && (at==0 || id in setOf("j","y","soft","hard")))
                }
            }
        }
        introGroups=letters.associateWith { groups.getValue(it) }
        data.getJSONObject("lines").keys().forEach { require(available("voice/$it.wav")){"Missing line $it"} }
        require(groups.values.flatten().distinct().size==pictures.size)
        require(labels.values.distinct().size==labels.size)
        // The original sorted decks and RNG order reproduce an in-progress 0.1.0–0.1.2 game.
        classic=mapOf("a" to listOf("a_iceberg","arch","stork"),"m" to listOf("bridge","fly","mak"),
            "o" to listOf("cloud","island","wasps"),"u" to listOf("duck","ear","hive"))
        require(classic.all { (key,deck)->groups.getValue(key).containsAll(deck) })
        val seen=mutableSetOf<Char>()
        val rows=data.getJSONArray("steps")
        val extra=data.getJSONArray("extra")
        require(rows.length()==baseCount)
        val catalog=MutableList(baseCount+extra.length()){i->
            val row=if(i<baseCount)rows.getJSONArray(i) else extra.getJSONArray(i-baseCount)
            val kind=row.getString(0)
            val cue=row.getString(1)
            val id=row.getString(2)
            val options=(3 until row.length()).map{row.getString(it)}
            require(available("voice/$cue.wav"))
            if(kind=="wake"){
                require(id in letters)
                seen.add(labels.getValue(id).single())
            }
            require((options+id).all{key->labels.getValue(key).all(seen::contains)})
            when(kind){
                "wake","hunt","initial" -> {
                    require(id in letters && options.isEmpty())
                    Step(kind,cue,id,listOf(id))
                }
                "balloon" -> {
                    require(options.size in 2..3 && id in options && options.distinct()==options)
                    Step(kind,cue,id,options)
                }
                "train","match" -> {
                    val first=options.first()
                    val cars=options.drop(1)
                    require(cars.size==2 && cars.distinct()==cars)
                    val target=cars.single{labels.getValue(first)+labels.getValue(it)==labels.getValue(id)}
                    Step(kind,cue,target,cars,first,id)
                }
                else -> error("Unknown step $kind")
            }.copy(template=i)
        }
        require(catalog[21].result=="mama" && catalog.size==38)
        require(catalog.filter{it.kind=="initial"}.map{it.sound}.toSet()==letters.toSet())
        require(catalog.filter{it.kind=="train"}.size==6 && catalog.filter{it.kind=="match"}.size==8)
        fun add(s:Step):Int{
            val id=catalog.size
            require(available("voice/${s.cue}.wav"))
            catalog+=s.copy(template=id)
            return id
        }
        // Every chapter has a permanent range of task IDs. Replays can cross chapters.
        pages=chapters.drop(1).map { lettersInLesson->
            val wake=lettersInLesson.mapIndexed { i,id->add(Step("wake",listOf("wake2","wake","wake3","wake4")[i],id,listOf(id))) }
            val bubbles=lettersInLesson.map { id->add(Step("balloon","pickLetter",id,lettersInLesson)) }
            val searches=lettersInLesson.map { id->
                val s=Step("hunt","startsWith",id,listOf(id))
                add(if(s.inWord)s.copy(cue="inside") else s)
            }
            val missing=lettersInLesson.map { id->
                val s=Step("initial","initial",id,lettersInLesson)
                add(if(s.inWord)s.copy(cue="hidden") else s)
            }
            listOf(wake[0],wake[1],bubbles[1],searches[0],bubbles[0],searches[1],
                wake[2],missing[0],bubbles[2],searches[2],wake[3],missing[1],searches[3],
                bubbles[3],missing[2],missing[3])
        }
        val rails=data.getJSONArray("rails")
        require(rails.length()==pages.size)
        railSets=List(rails.length()){chapter->
            val known=chapters.take(chapter+2).flatten().map {labels.getValue(it).single()}.toSet()
            List(2){k->
                val tasks=rails.getJSONArray(chapter).getJSONArray(k)
                require(tasks.length()>=3)
                List(tasks.length()){j->
                    val (first,last,result)=strings(tasks.getJSONArray(j))
                    val output=labels.getValue(result)
                    require(output.all{it in known} && labels.getValue(first)+labels.getValue(last)==output)
                    val options=if(k==0)listOf("a","u","o","i") else if(last in alphabet)
                        listOf("m","s","n","t","k") else listOf("ma","mo","mu","sa","so","su")
                    val candidates=options.filter{it!=last && labels.getValue(it)!=labels.getValue(last)}
                    add(Step(if(k==0)"train" else "match",if(k==0)"makeUnit" else "makeWord",
                        last,candidates+last,first,result))
                }
            }
        }
        templates=catalog
        for(id in "intro up day goal again again2 nice nice2 nice3 nice4 hint join repeat pause home win friends listen echo review together another look demo initial2 album albumHelp".split(" "))
            require(available("voice/$id.wav"))
    }

    // Immutable template IDs are persisted, while the positions of tasks may change.
    // The first train cycle includes every syllable twice in four lessons.
    private val trains=listOf(
        listOf(16,17,27, 19,28,21), // МА МУ СО • АУ СОМ МАМА
        listOf(18,26,25, 20,30,29), // МО СУ СА • УА УМ САМ
        listOf(16,25,27, 32,31,21), // МА СА СО • АМ УС МАМА
        listOf(26,17,18, 19,20,30), // СУ МУ МО • АУ УА УМ
        listOf(25,27,16, 29,21,28), // СА СО МА • САМ МАМА СОМ
        listOf(17,18,26, 31,32,20)  // МУ МО СУ • УС АМ УА
    )

    fun lesson(seed:Long,reviews:List<Int> = emptyList(),run:Int=1,version:Int=3,chapter:Int=0):List<Step>{
        require(run>=1 && reviews.size<=3 && reviews.all { it in templates.indices })
        require(reviews.map { templates[it].topic }.distinct().size==reviews.size)
        if(version==0)return classicLesson(seed,reviews)
        require(version==3 && chapter in chapters.indices)
        if(chapter>0)return chapterLesson(seed,reviews,run,chapter)
        if(reviews.any{templates[it].extended}){
            val original=lesson(seed,reviews.filterNot{templates[it].extended},run)
            val player=Random(seed xor (run*559L))
            val queue=original.drop(baseCount).iterator()
            return original.take(baseCount)+reviews.map{ id->
                if(templates[id].extended) makeStep(templates[id],player,true,original) else queue.next()
            }
        }
        val round=run-1
        val rng=Random(seed xor (run*0x5DEECE66DL))
        val phase=round%trains.size
        // Five distinct correct pictures in five consecutive runs, with three shown per wake.
        val profile=Random(seed)
        val decks=introGroups.mapValues { (_,items)->
            val deck=items.shuffled(profile)
            val index=(round%deck.size)*2%deck.size
            deck.drop(index)+deck.take(index)
        }
        val base=mutableListOf(0,1,2,3,4,5,6,7,8,9,10,11,22,23,24)
        val reverseSlot=listOf(11,14,8)[phase%3]
        val letter=templates[base[reverseSlot]].sound
        fun reverse(sound:String)=templates.single{it.kind=="initial" && it.sound==sound}.template
        base[reverseSlot]=reverse(letter)
        base+=reverse(listOf("s","a","u","m","o","a")[phase])
        val train=trains[phase]
        base+=if(run==1) train else train.take(3).shuffled(rng)+train.drop(3).shuffled(rng)
        val learned=mutableListOf<String>()
        val route=mutableListOf<Step>()
        val used=mutableMapOf<String,Int>()
        val distractors=introGroups.mapValues{it.value.shuffled(rng).toMutableList()}
        for(index in base+reviews){
            val s=templates[index]
            val retry=route.size>=baseCount
            val deck=decks[s.sound].orEmpty()
            fun nextCard():String {
                val n=used.getOrDefault(s.sound,0)
                used[s.sound]=n+1
                return deck[n]
            }
            val step=when(s.kind){
                "wake"->{
                    learned.add(s.sound)
                    s.copy(examples=deck.take(3).shuffled(rng))
                }
                "hunt"->{
                    val correct=nextCard()
                    val others=decks.keys.filter{it!=s.sound}.shuffled(rng).take(2).map{key->
                        val pool=distractors.getValue(key)
                        if(pool.isEmpty())pool.addAll(decks.getValue(key).shuffled(rng))
                        val i=pool.indexOfFirst { it!=decks.getValue(key).first() }
                        pool.removeAt(i.coerceAtLeast(0))
                    }
                    s.copy(target=correct,options=others+correct)
                }
                "initial","balloon"->{
                    val alternatives=learned.filter{it!=s.sound}.shuffled(rng).take(2)
                    if(s.kind=="initial")s.copy(options=alternatives+s.target,picture=nextCard(),
                        cue=if(route.size==reverseSlot)"initial" else "initial2")
                    else s.copy(options=alternatives+s.target)
                }
                "train"->{
                    val other=listOf("a","u","o").filter{it!=s.target}.random(rng)
                    s.copy(options=listOf(s.target,other))
                }
                else->s
            }
            var options=step.options.shuffled(rng)
            val previous=if(retry)route.firstOrNull{ it.topic==step.topic } else null
            if(previous!=null && previous.options.indexOf(previous.target)==options.indexOf(step.target))
                options=options.drop(1)+options.first()
            route.add(step.copy(options=options,review=retry))
        }
        return route
    }

    private fun chapterLesson(seed:Long,reviews:List<Int>,run:Int,chapter:Int):List<Step>{
        val rng=Random(seed xor (run*0x5DEECE66DL) xor (chapter.toLong() shl 36))
        val list=mutableListOf<Step>()
        val page=pages[chapter-1]
        val trains=railSets[chapter-1].flatMap { set->
            val offset=((run-1)/chapters.size)%set.size
            (set.drop(offset)+set.take(offset)).take(3).shuffled(rng)
        }
        for(id in page+trains+reviews){
            list+=makeStep(templates[id],rng,list.size>=baseCount,list)
        }
        return list
    }

    private fun makeStep(source:Step,rng:Random,retry:Boolean,earlier:List<Step>):Step{
        val sound=source.sound
        val chapter=chapters.firstOrNull{sound in it}.orEmpty()
        val learned=earlier.filter{it.kind=="wake"}.map{it.sound}
        val deck=groups[sound].orEmpty()
        val old=earlier.filter{it.sound==sound}
        val shown=old.firstOrNull{it.kind=="wake"}?.examples?:deck.shuffled(rng)
        val used=old.flatMap{listOf(it.picture,it.target)}
        fun card()=(shown.filterNot{it in used}.ifEmpty{deck.filterNot{it in used}}.ifEmpty{
            deck.filterNot { id->old.any{it.topic==source.topic && (it.picture==id || it.target==id)}}
        }).random(rng)
        val step=when(source.kind){
            "wake"->source.copy(examples=deck.shuffled(rng).take(3))
            "initial","balloon"->{
                val pool=if(retry)chapter else learned
                val others=pool.filter{it!=sound}.shuffled(rng).take(2)
                source.copy(options=others+sound,picture=if(source.kind=="initial")card() else "")
            }
            "hunt"->{
                val correct=card()
                val ch=labels.getValue(sound)
                // No other choice can contain the requested letter in the inside-word game.
                val otherKeys=(chapter+chapters.first()).distinct().filter { it!=sound }
                val options=otherKeys.shuffled(rng).mapNotNull{other->
                    groups.getValue(other).filter{candidate->
                        val word=labels.getValue(candidate)
                        if(source.inWord)!word.contains(ch) else !word.startsWith(ch)
                    }.randomOrNull(rng)
                }.take(2)
                source.copy(target=correct,options=options+correct)
            }
            else->source.copy(options=listOf(source.target,source.options.filter{it!=source.target}.random(rng)))
        }
        var options=step.options.shuffled(rng)
        val previous=earlier.firstOrNull{it.topic==step.topic}
        if(retry && previous!=null && previous.options.indexOf(previous.target)==options.indexOf(step.target))
            options=options.drop(1)+options.first()
        return step.copy(options=options,review=retry)
    }

    // The saved seed reproduces the exact order after process death.
    private fun classicLesson(seed:Long,reviews:List<Int>):List<Step> {
        require(reviews.size<=3 && reviews.distinct()==reviews)
        val rng=Random(seed)
        val decks=classic.mapValues { it.value.shuffled(rng) }
        val used=mutableMapOf<String,Int>()
        val result=mutableListOf<Step>()
        for(index in (0 until baseCount)+reviews){
            val s=templates[index]
            val retry=result.size>=baseCount
            val step=if(s.kind=="hunt"){
                val count=used.getOrDefault(s.sound,0)
                used[s.sound]=count+1
                val correct=decks.getValue(s.sound)[count]
                val others=decks.keys.filter{it!=s.sound}.shuffled(rng).take(2)
                    .map{decks.getValue(it).random(rng)}
                s.copy(target=correct,options=others+correct)
            } else if(s.kind=="wake")s.copy(examples=classic.getValue(s.sound)) else s
            var order=step.options.shuffled(rng)
            if(retry && order.size>1 && order.indexOf(step.target)==result[index].options.indexOf(result[index].target))
                order=order.drop(1)+order.first()
            result.add(step.copy(options=order,review=retry))
        }
        return result
    }

    // Carry only topics that needed help in the most recent session.
    // Persistent review IDs refer to templates, even if the next lesson omits that topic.
    fun nextReviews(steps:List<Step>,results:List<Result>):List<Int>{
        data class Candidate(val index:Int,val priority:Int,val attempts:Int,val level:Int)
        return results.groupBy { steps[it.idx].topic }.values.mapNotNull { answers->
            val hard=answers.filter { it.outcome=="help" || it.outcome=="guided" }
            if(hard.isEmpty())return@mapNotNull null
            val original=answers.firstOrNull { it.idx<baseCount && it in hard }
                ?: answers.firstOrNull { it.idx<baseCount } ?: hard.first()
            val index=steps[original.idx].template
            val priority=when {
                hard.any { it.idx>=baseCount } -> 2
                answers.none { it.idx>=baseCount } -> 1
                else -> 0
            }
            Candidate(index,priority,hard.sumOf { maxOf(1,it.errors) },hard.maxOf { it.level })
        }.sortedWith(compareByDescending<Candidate> { it.priority }
            .thenByDescending { it.attempts }.thenByDescending { it.level }.thenBy { it.index })
            .take(2).map { it.index }
    }

    fun queue(previous:List<Int>,index:Int,round:Round):List<Int>{
        if(index>=baseCount || previous.size>=3 || round.outcome !in setOf("help","guided"))return previous
        val s=round.step
        if(previous.any{templates[it].topic==s.topic})return previous
        return previous+s.template
    }
}

data class Round(val step:Step, val removed:Set<String> = emptySet(), val level:Int=0,
                 val errors:Int=0, val position:Int=0) {
    val items=step.options.filterNot{it in removed}
    val selected get()=items[position]
    val correct get()=selected==step.target
    val outcome get()=when {
        step.kind=="wake" || step.kind=="demo" -> "shown"
        level>=4 -> "guided"
        errors>0 || level>=2 -> "help"
        else -> "first"
    }
    fun move(dir:Int)=copy(position=(position+dir).coerceIn(0,items.lastIndex))
    private fun remove(id:String):Round {
        require(id!=step.target && id in items)
        return copy(removed=removed+id,position=(position-if(items.indexOf(id)<position) 1 else 0).coerceIn(0,items.size-2))
    }
    fun error()=remove(selected).copy(errors=errors+1)
    fun assist(stage:Int):Round {
        val next=copy(level=maxOf(level,stage))
        return when {
            stage==3 && items.size>2 -> next.remove(items.last{it!=step.target})
            stage==4 -> next.copy(position=items.indexOf(step.target))
            else -> next
        }
    }
}
fun hintAt(ms:Long)= (ms/5000).coerceIn(0,4).toInt()




