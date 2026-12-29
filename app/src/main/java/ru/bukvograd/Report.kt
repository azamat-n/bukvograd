// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

data class SkillRow(val title:String,val first:Int,val total:Int,val practice:String)
data class LessonReport(val rows:List<SkillRow>,val reviews:List<Pair<String,Boolean>>,val next:List<String>)

fun Course.report(steps:List<Step>,results:List<Result>):LessonReport {
    val topics=linkedMapOf("balloon" to "Узнать букву","hunt" to if(steps.first().extended)"Найти картинку" else "Первый звук",
        "train" to "Собрать слог","match" to "Собрать слово")
    fun Step.label()=labels.getValue(result.ifEmpty { sound })
    val answers=results.map { steps[it.idx] to (it.outcome=="first") }
    val rows=topics.map { (kind,name)->
        val group=answers.filter { (step,_)-> !step.review && (step.kind==kind || kind=="balloon" && step.kind=="initial") }
        val helped=group.filterNot { it.second }.map { it.first.label() }.distinct()
        SkillRow(name,group.count { it.second },group.size,helped.joinToString("   "))
    }
    fun topicName(step:Step):String {
        val prefix=when(step.kind){"hunt"->if(step.extended)"Картинка " else "Звук ";"balloon"->"Буква ";"initial"->if(step.inWord)"В слове " else "Начало ";else->""}
        return prefix+step.label()
    }
    val reviews=answers.filter { it.first.review }.map { (step,first)->
        topicName(step) to first
    }
    val next=if(results.size==steps.size)nextReviews(steps,results).map { topicName(template(it)) } else emptyList()
    return LessonReport(rows,reviews,next)
}
