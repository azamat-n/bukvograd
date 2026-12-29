// Copyright © 2026 Azamat Nugmanov. All rights reserved. See LICENSE.
package ru.bukvograd

import android.graphics.*
import kotlin.math.*

class Scene(val game:MainActivity) {
    val ink=Color.rgb(39,48,82)
    val cream=Color.rgb(255,251,229)
    val sun=Color.rgb(255,204,53)
    val red=Color.rgb(223,68,72)
    val teal=Color.rgb(13,145,139)
    val violet=Color.rgb(110,75,179)
    val blue=Color.rgb(40,114,186)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val font=Typeface.create("sans-serif-black",Typeface.BOLD)
    val rect=RectF()
    private fun load(id:String)=game.assets.open("$id.png").use{BitmapFactory.decodeStream(it)!!}
    private val scenery=listOf("town","tucha0","tucha1","tucha2","tucha3","tucha4").associateWith(::load)
    // Keep at most eight decoded cards in memory on low-RAM televisions.
    private val cards=object:android.util.LruCache<String,Bitmap>(8){
        override fun create(key:String)=load(key)
    }
    lateinit var c:Canvas
    var wave=0f
    var elapsed=0f
    fun tile(x:Float,y:Float,w:Float,h:Float,r:Float,color:Int){
        paint.color=color;c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,r,r,paint)
    }
    fun pic(name:String,x:Float,y:Float,w:Float,h:Float){
        rect.set(x-w/2,y-h/2,x+w/2,y+h/2)
        paint.color=Color.WHITE;c.drawBitmap(scenery[name] ?: checkNotNull(cards.get(name)),null,rect,paint)
    }
    fun text(s:String,x:Float,y:Float,size:Float,col:Int=ink){
        paint.typeface=font;paint.textSize=size;paint.textAlign=Paint.Align.CENTER;paint.color=col
        c.drawText(s,x,y-(paint.ascent()+paint.descent())*.5f,paint)
    }
    fun dot(x:Float,y:Float,r:Float,col:Int){paint.color=col;c.drawCircle(x,y,r,paint)}
    fun star(x:Float,y:Float,r:Float,col:Int){
        val p=Path()
        repeat(10){
            val a=(PI*it/5-PI/2).toFloat()
            val rr=if(it%2==0)r else .52f*r
            if(it==0)p.moveTo(x,y-rr) else p.lineTo(x+rr*cos(a),y+rr*sin(a))
        }
        p.close();paint.color=col;c.drawPath(p,paint)
    }
    fun panel(x:Float,y:Float,w:Float,h:Float,focus:Boolean=false,r:Float=56f,bg:Int=cream){
        tile(x,y+21,w+8,h+8,r+4,0x362a4152)
        if(focus){
            val q=36+wave*5
            tile(x,y,w+q+12,h+q+12,r+25,ink)
            tile(x,y,w+q,h+q,r+18,sun)
        }
        tile(x,y,w,h,r,bg)
    }
    fun triangle(x:Float,y:Float,dir:Int){
        val p=Path()
        p.moveTo(x-15*dir,y-22);p.lineTo(x+13*dir,y);p.lineTo(x-15*dir,y+22);p.close()
        paint.color=cream;c.drawPath(p,paint)
    }
    fun command(many:Boolean,active:Boolean){
        tile(1100f,944f,if(many)296f else 160f,106f,56f,ink)
        if(many){triangle(1008f,944f,-1);triangle(1192f,944f,1)}
        tile(1100f,944f,112f,76f,40f,if(active)sun else cream)
        text(if(active)"OK" else "•••",1100f,941f,46f)
    }
    private fun letterColor(letter:Char)=when(letter){
        'А'->red
        'У'->blue
        'М'->violet
        'С'->0xffbf501c.toInt()
        'О'->teal
        'Ъ','Ь'->0xff6c597b.toInt()
        'Е','Ё','И','Ы','Э','Ю','Я'->0xffcb4158.toInt()
        'Н','Р','В','Ж','Ф','Й'->blue
        'К','П','Д','Ч','Ц'->0xff996025.toInt()
        'Т','Б','З','Щ'->violet
        else->teal
    }
    private fun speaker(x:Float,y:Float,col:Int){
        tile(x-15,y,15f,23f,4f,col)
        val horn=Path()
        horn.moveTo(x-15,y);horn.lineTo(x+2,y-22);horn.lineTo(x+2,y+22);horn.close()
        paint.color=col
        c.drawPath(horn,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=5f
        paint.strokeCap=Paint.Cap.ROUND
        for(r in listOf(14f,24f))c.drawArc(x-r,y-r,x+r,y+r,-43f,86f,false,paint)
        paint.style=Paint.Style.FILL
        paint.strokeCap=Paint.Cap.BUTT
    }
    private fun replayButton(){
        val active=game.replaying || game.hint==1 && game.clock<6600
        tile(268f,948f,345f,88f,44f,ink)
        dot(147f,948f,33f,if(active)sun else cream)
        text("↑",147f,944f,47f)
        if(game.family.volume!=0)speaker(222f,948f,if(active)sun else cream)
        text("Ещё раз",if(game.family.volume==0)296f else 331f,945f,35f,cream)
    }
    private fun question(){
        val s=game.round.step
        val goal=game.round.prompt(game.family.volume==0,game.hint,game.mode==Mode.WRONG) ?: return
        val label=game.course.labels.getValue(goal)
        val caption=when(s.kind){
            "hunt" -> if(s.inWord)"В слове" else if(s.extended)"Первая буква" else "Первый звук"
            "balloon" -> "Найди букву"
            "initial" -> if(s.inWord)"В слове" else "Первая буква"
            "match" -> "Собери слово"
            else -> "Собери слог"
        }
        // Outside the choices, so the visual cue never obscures the highlighted card.
        panel(268f,254f,358f,199f,false,49f)
        val tail=Path()
        tail.moveTo(227f,344f);tail.lineTo(284f,344f);tail.lineTo(264f,387f);tail.close()
        paint.color=cream;c.drawPath(tail,paint)
        text(caption,268f,203f,36f)
        val scale=when{label.length>=4->66f;label.length==3->80f;else->101f}
        text(label,268f,283f,scale+if(game.replaying)5*wave else 0f,letterColor(label.first()))
    }
    private fun mark(name:String):Int{
        val id=if(game.mode==Mode.ALBUM)game.album.sound else game.round.step.sound
        val letter=game.course.labels[id]?:return 0
        return game.course.labels.getValue(name).indexOf(letter).coerceAtLeast(0)
    }
    private fun word(name:String,x:Float,y:Float,maxWidth:Float,size:Float){
        val label=game.course.labels.getValue(name)
        val index=mark(name)
        paint.typeface=font
        paint.textSize=size
        val fitted=size*min(1f,maxWidth/paint.measureText(label))
        paint.textSize=fitted
        val left=x-paint.measureText(label)/2
        val pos=left+paint.measureText(label,0,index)
        val lead=paint.measureText(label,index,index+1)
        val base=y-(paint.ascent()+paint.descent())*.5f
        paint.textAlign=Paint.Align.LEFT
        paint.color=ink
        if(index>0)c.drawText(label,0,index,left,base,paint)
        paint.color=letterColor(label[index])
        c.drawText(label,index,index+1,pos,base,paint)
        tile(pos+lead/2,base+fitted*.11f,lead*.84f,max(5f,fitted*.067f),4f,paint.color)
        paint.color=ink
        if(index<label.lastIndex)c.drawText(label,index+1,label.length,pos+lead,base,paint)
        paint.textAlign=Paint.Align.CENTER
    }
    private fun example(name:String,time:Long,wake:Boolean){
        val age=(time-if(wake)game.pictureSince else game.epoch).coerceAtLeast(0)
        val t=(age/220f).coerceIn(0f,1f)
        val rise=(1f-t)*(1f-t)*30
        c.save()
        c.translate(0f,rise)
        pictureCard(name)
        if(wake){
            val tone=letterColor(game.course.labels.getValue(name)[mark(name)])
            val which=game.round.step.examples.indexOf(name)
            repeat(3){ i->dot(1295f+i*36f,728f,if(i==which)11f else 7f,if(i==which)tone else 0xffc7d7d4.toInt())}
        }else{
            star(1604f,340f,78+wave*4,ink);star(1604f,340f,69+wave*4,sun)
        }
        c.restore()
    }
    private fun pictureCard(name:String){
        val label=game.course.labels.getValue(name)
        panel(1100f,543f,1090f,496f,false,72f)
        tile(824f,543f,414f,408f,65f,0xffdff4ef.toInt())
        pic(name,824f,543f,358f,358f)
        val tone=letterColor(label[mark(name)])
        tile(1331f,457f,254f,151f,58f,tone)
        val first=label[mark(name)]
        text("$first ${first.lowercaseChar()}",1331f,448f,98f,cream)
        word(name,1331f,627f,517f,119f)
    }
    private fun gridScreen(time:Long){
        val book=game.album
        text("Азбука",960f,124f,100f)
        panel(960f,483f,1690f,555f,r=72f)
        book.letters.forEachIndexed { index,id->
            val ch=game.course.labels.getValue(id)
            val chosen=index==book.page
            val x=960f+(index%11-5)*143f
            val y=480f+(index/11-1)*164f
            if(chosen){
                tile(x,y,155f,169f,45f,ink)
                tile(x,y,144f,158f,39f,sun)
            }
            tile(x,y+5,118f,130f,29f,0x38273052)
            tile(x,y,118f,130f,29f,letterColor(ch.first()))
            text(ch,x,y-4,if(chosen)94f else 82f,cream)
        }
        val id=book.sound
        val ch=game.course.labels.getValue(id)
        val chapter=game.course.chapters.indexOfFirst{it.contains(id)}
        tile(960f,866f,1512f,138f,55f,ink)
        pic(if(game.openMouth(time))"tucha1" else "tucha0",317f,858f,139f,147f)
        text("$ch ${ch.lowercase()}",523f,862f,74f,sun)
        text("Занятие ${chapter+1}",821f,862f,43f,cream)
        book.cards.take(3).forEachIndexed{i,name->
            val x=1110f+i*126f
            tile(x,866f,106f,106f,26f,cream)
            pic(name,x,866f,95f,95f)
        }
        text("OK   Открыть",1559f,862f,35f,sun)
        tile(960f,989f,1170f,68f,34f,ink)
        text("↑ ↓ ← →   Выбрать букву          Назад   На площадь",960f,985f,37f,cream)
    }
    private fun albumScreen(time:Long){
        val book=game.album
        text("Картинки",960f,115f,91f)
        tile(1602f,112f,270f,74f,37f,ink)
        text("${book.page+1}  /  33",1602f,110f,42f,cream)
        tile(260f,833f,331f,42f,21f,0x35374c45)
        val pose=when {
            game.openMouth(time)->"tucha1"
            elapsed<1.6f->"tucha2"
            time%4700<140->"tucha4"
            else->"tucha0"
        }
        pic(pose,253f,617f+wave*7,414f,434f)
        // Letter rail and picture strip follow the two axes on the remote.
        tile(577f,540f,195f,686f,59f,ink)
        repeat(5){i->
            val id=book.letters[Math.floorMod(book.page+i-2,book.letters.size)]
            val y=278f+i*131f
            val ch=game.course.labels.getValue(id)
            val chosen=i==2
            if(chosen)tile(577f,y,170f,121f,38f,sun)
            tile(577f,y,if(chosen)143f else 128f,if(chosen)98f else 88f,28f,letterColor(ch.first()))
            text(ch,577f,y-3,if(chosen)81f else 68f,cream)
        }
        c.save()
        c.translate(168f,-98f)
        pictureCard(book.word)
        c.restore()
        tile(1268f,803f,1090f,160f,52f,ink)
        triangle(765f,803f,-1)
        triangle(1771f,803f,1)
        book.cards.forEachIndexed { i,id->
            val x=1268f+(i-book.cards.lastIndex*.5f)*189f
            val chosen=i==book.index
            if(chosen)tile(x,803f,171f,148f,39f,sun)
            tile(x,803f,if(chosen)145f else 130f,if(chosen)125f else 110f,28f,cream)
            val size=if(chosen)115f else 98f
            pic(id,x,803f,size,size)
        }
        tile(960f,961f,1650f,86f,43f,ink)
        text("↑ ↓   Буква",341f,959f,40f,cream)
        text("← →   Картинка",690f,959f,40f,cream)
        text(if(game.family.volume==0)"Звук выключен" else "OK   Послушать",1110f,959f,40f,sun)
        text("Назад   Азбука",1535f,959f,40f,cream)
    }
    fun draw(canvas:Canvas,time:Long,w:Float,h:Float){
        c=canvas;c.save();c.scale(w/1920,h/1080)
        wave=sin(time*.004).toFloat()
        elapsed=(time-game.epoch).coerceAtLeast(0)/1000f
        pic("town",960f,540f,1920f,1080f)
        val mode=game.mode
        if(mode==Mode.HOME || mode==Mode.GATE || mode==Mode.SETTINGS || mode==Mode.INFO || mode==Mode.PRIVACY || mode==Mode.RESET){
            familyScreen(mode,time)
            c.restore()
            return
        }
        if(mode==Mode.GRID){gridScreen(time);c.restore();return}
        if(mode==Mode.ALBUM){
            albumScreen(time)
            c.restore()
            return
        }
        if(mode==Mode.REPORT){
            drawReport(game.report)
            c.restore()
            return
        }
        val s=game.round.step
        val ok=mode==Mode.SUCCESS
        val play=mode==Mode.PLAY
        val title=when(mode){
            Mode.PAUSE->"Отдохнём?"
            Mode.WIN->"Молодец!"
            Mode.MOUTH->"Повтори за Тучей"
            else->when(s.kind){
                "hunt"->if(s.extended)"Найди картинку" else "Звуковая охота"
                "initial"->if(s.inWord)"Какая буква?" else "Первая буква"
                "balloon"->"Шарики-буквы"
                "train","match"->"Слоговой поезд"
                else->if(game.cp.idx==0)"Буквоград" else "Разбуди букву"
            }
        }
        text(title,960f,118f,87f,0x441b4761)
        text(title,960f,110f,87f,ink)
        tile(960f,212f,810f,56f,28f,ink)
        for(i in game.steps.indices){
            val x=960f+(i-game.steps.lastIndex/2f)*31f
            dot(x,212f,if(i==game.cp.idx)13f else 8f,when{
                i==game.cp.idx->sun;i<game.cp.idx->0xff77efc2.toInt();else->0xff697494.toInt()})
        }
        val point=play && (game.hint==4 || game.hint==1 && game.clock<6600)
        val speaking=game.openMouth(time)
        val tucha=when {
            ok || mode==Mode.WIN -> if(speaking) "tucha3" else "tucha4"
            point || (game.cp.idx==0 && elapsed<.8f && mode==Mode.PLAY) -> "tucha2"
            speaking -> "tucha1"
            time%4700<145 -> "tucha4"
            else -> "tucha0"
        }
        tile(268f,863f,334f,42f,21f,0x30374c45)
        pic(tucha,268f,641f+wave*9-(if(ok)abs(wave)*42 else 0f),432f,452f)
        if(mode==Mode.PAUSE || mode==Mode.WIN){
            if(mode==Mode.WIN){
                repeat(18){
                    val a=it*2.4f;val z=250+it*15f
                    star(1080+cos(a)*z,501+sin(a)*z*.46f,21+wave*4,if(it%2==0)cream else sun)
                }
                star(1100f,487f,202f+wave*8,ink);star(1100f,487f,185f+wave*8,sun)
                val learned=game.steps.filter { it.kind=="wake" }.map {game.course.labels.getValue(it.target).first()}
                learned.forEachIndexed { i,ch->
                    val x=1100f+170f*(i-learned.lastIndex*.5f)
                    val p=((elapsed-.25f-.12f*i)/.4f).coerceIn(0f,1f)
                    val y=757f+31f*(1-p)*(1-p)-sin(p*3.14159f)*22f
                    tile(x,y+8,137f,125f,38f,ink)
                    tile(x,y,137f,125f,38f,letterColor(ch))
                    text(ch.toString(),x,y-4,89f,cream)
                }
                tile(1595f,147f,418f,85f,43f,ink)
                star(1449f,145f,32f,sun)
                text("Всего звёзд   ${game.cp.stars}",1629f,145f,36f,cream)
            }else{
                panel(875f,559f,314f,301f,game.menu==0)
                c.save();c.translate(875f,559f);c.scale(4f,4f)
                tile(0f,0f,63f,63f,32f,teal);triangle(4f,0f,1);c.restore()
                run{
                    panel(1310f,559f,314f,301f,game.menu==1)
                    tile(1310f,592f,142f,117f,17f,red)
                    val path=Path();path.moveTo(1200f,548f);path.lineTo(1310f,440f);path.lineTo(1420f,548f)
                    paint.color=ink;c.drawPath(path,paint);tile(1310f,615f,48f,72f,8f,cream)
                }
            }
            if(mode==Mode.WIN){
                button("Выход",984f,944f,380f,game.menu==0)
                button("На площадь",1450f,944f,435f,game.menu==1)
            }else command(true,true)
            tile(410f,944f,510f,84f,42f,ink)
            text("↑   Итоги для родителей",410f,942f,37f,cream)
        } else if(mode==Mode.MOUTH){
            panel(1100f,560f,820f,490f)
            tile(1100f,560f,410f,137f,70f,red)
            tile(1100f,560f,344f,if(elapsed<1.6f)10f else 34f,17f,ink)
            text("М",1100f,400f,116f)
        } else {
            if(play || mode==Mode.WRONG || (mode==Mode.INTRO && game.picture==null))question()
            if(play)replayButton()
            when{
                ok && s.kind=="wake" && game.picture!=null -> example(game.picture!!,time,true)
                ok && s.kind=="hunt" -> example(s.target,time,false)
                s.kind=="initial" -> if(ok)example(s.picture,time,false) else initial(time)
                s.kind=="train" || s.kind=="match" -> train(ok)
                else -> choices(ok,time)
            }
            command(game.round.items.size>1 && game.hint!=4,play)
        }
        c.restore()
    }
    private fun button(label:String,x:Float,y:Float,width:Float,active:Boolean){
        tile(x,y,width,104f,52f,ink)
        if(active)tile(x,y,width-14,90f,46f,sun)
        text(label,x,y-3,43f,if(active)ink else cream)
    }
    private fun familyScreen(mode:Mode,time:Long){
        val f=game.family
        val selected=game.menu
        if(mode==Mode.HOME){
            val locked=f.blocked(game.date)
            text("Буквоград",960f,148f,116f)
            tile(443f,849f,423f,46f,23f,0x35374c45)
            val pose=when {
                game.openMouth(time)->"tucha1"
                time%4600<135->"tucha4"
                elapsed<1.6f || time%9700<790->"tucha2"
                else->"tucha0"
            }
            pic(pose,444f,570f+9*wave,586f,613f)
            panel(1230f,563f,875f,683f)
            val chapter=game.selectedChapter
            val letters=game.course.chapters[chapter]
            val active=selected==0 && !locked
            val pass=game.cp.badges and (1 shl chapter)!=0
            tile(1230f,300f,738f,104f,48f,ink)
            if(active){
                triangle(908f,300f,-1);triangle(1552f,300f,1)
            }
            text("Занятие ${chapter+1}",1080f,298f,41f,cream)
            text(letters.joinToString(" "){game.course.labels.getValue(it)},1372f,298f,46f,sun)
            if(pass)star(1221f,299f,21f,sun)
            tile(432f,258f,407f,79f,37f,ink)
            star(284f,256f,30f,sun)
            text("Всего звёзд  ${game.cp.stars}",464f,256f,36f,cream)
            repeat(8){i->
                val x=1230f+(i-3.5f)*49f
                if(game.cp.badges and (1 shl i)!=0)star(x,374f,17f,0xffcb7d00.toInt())
                else dot(x,374f,if(i==chapter)13f else 8f,if(i==chapter)violet else 0xffb3bdc7.toInt())
            }
            val label=when{
                locked->"На сегодня всё"
                !game.unfinished(chapter)->"Играть"
                else->"Продолжить"
            }
            button(label,1230f,446f,650f,selected==0)
            if(!locked){
                c.save()
                c.translate(1003f,446f)
                if(selected==0){dot(0f,0f,37f,teal)}
                triangle(4f,0f,1)
                c.restore()
            }
            button("Азбука",1230f,568f,650f,selected==1)
            if(!locked){
                tile(995f,563f,54f,52f,10f,teal)
                tile(1005f,573f,55f,51f,10f,cream)
                pic("duck",1005f,573f,45f,45f)
            }
            button("Для родителей",1230f,690f,650f,selected==2)
            button("Выход",1230f,812f,650f,selected==3)
            if(game.finished && selected==0){
                tile(426f,919f,480f,75f,38f,ink)
                text("↑   Итоги занятия",426f,916f,37f,cream)
            }
            tile(1250f,963f,1060f,75f,38f,ink)
            text(if(locked)"Новое занятие завтра" else if(selected==0)"← →   Занятие      ↑ ↓   Меню      OK   Играть" else "↑ ↓   Выбрать          OK   Открыть",1250f,960f,37f,cream)
            return
        }
        panel(960f,537f,1570f,915f)
        text(when(mode){
            Mode.INFO->"Об игре"
            Mode.PRIVACY->"Политика конфиденциальности"
            Mode.RESET->"Сбросить прогресс?"
            else->"Для родителей"
        },960f,182f,72f)
        when(mode){
            Mode.SETTINGS->{
                val limit=if(f.cap==0)"Без лимита" else f.cap.toString()
                val sample=game.samples[game.sample]
                val sound=if(sample=="join")"Мммма" else game.course.labels.getValue(sample)
                val items=listOf("Громкость Тучи" to "${f.volume}%","Занятий в день" to limit,
                    "Послушать" to sound,"Об игре" to "OK","Конфиденциальность" to "OK","Сбросить прогресс" to "OK","На площадь" to "OK")
                items.forEachIndexed { index,(title,value)->
                    val y=290f+index*88f
                    val focus=index==selected
                    tile(960f,y,1280f,79f,35f,if(focus)sun else 0xffe2f3ef.toInt())
                    text(title,704f,y,40f)
                    text(if(index<3)"‹   $value   ›" else value,1340f,y,39f)
                }
                text("Сегодня завершено   ${f.today(game.date)}        ↑ ↓   Выбор        ← →   Изменить",960f,925f,36f)
            }
            Mode.PRIVACY->{
                listOf("«Буквоград» работает без регистрации и интернета.",
                    "Игра не собирает и не передаёт персональные данные.",
                    "Нет рекламы, аналитики, доступа к камере и микрофону.",
                    "Ответы, подсказки и звёзды нужны для итогов и повторения.",
                    "Они остаются на устройстве до сброса прогресса.",
                    "Для удаления настроек и счётчика тоже очистите данные",
                    "игры в настройках Android TV или удалите приложение.",
                    "Азамат Нугманов   •   github.com/azamat-n/bukvograd").forEachIndexed{i,line->
                    text(line,960f,301f+i*70f,39f)
                }
                button("OK   Назад",960f,909f,443f,true)
            }
            Mode.INFO->{
                listOf("Игра для детей 4–5 лет и их родителей.",
                    "В восьми занятиях Туча знакомит со всеми 33 буквами.",
                    "В «Азбуке» ребёнок листает 109 картинок без оценок.",
                    "Занятия можно менять стрелками влево и вправо.",
                    "Игра не записывает и не оценивает речь.",
                    "За занятие даётся звезда. Трудные темы вернутся.",
                    "На паузе или после занятия нажмите ↑ для итогов.",
                    "Прогресс хранится на этом устройстве.").forEachIndexed{i,line->
                    text(line,960f,301f+i*70f,40f)
                }
                button("OK   Назад",960f,909f,443f,true)
            }
            Mode.GATE->{
                text("Решите пример и выберите ответ стрелками",960f,336f,48f)
                text("${game.factor} × 3",960f,490f,110f,violet)
                button("‹    ${game.guess}    ›",960f,655f,422f,true)
                text("OK   Подтвердить          Назад   Отмена",960f,830f,42f)
            }
            Mode.RESET->{
                text("Удалятся звёзды, история и текущее занятие.",960f,353f,48f)
                text("Громкость, лимит и счётчик за сегодня сохранятся.",960f,452f,44f)
                text("Восстановить прогресс будет нельзя.",960f,560f,44f,violet)
                button("Отмена",668f,758f,473f,selected==0)
                button("Удалить",1252f,758f,473f,selected==1)
            }
            else->Unit
        }
    }
    private fun drawReport(report:LessonReport){
        panel(960f,532f,1610f,898f,false,66f)
        text("Как прошло занятие",960f,173f,70f)
        pic("tucha4",1620f,176f,150f,157f)
        star(293f,175f,56f,sun)
        text("Задание",482f,291f,39f,violet)
        text("С первого раза",953f,291f,39f,violet)
        text("С помощью",1436f,291f,39f,violet)
        report.rows.forEachIndexed { index,row->
            val y=374f+index*89f
            if(index%2==0)tile(960f,y,1460f,85f,29f,0xffe2f3ef.toInt())
            text(row.title,482f,y,42f)
            text(if(row.total==0)"—" else "${row.first} из ${row.total}",953f,y,44f)
            text(row.practice.ifEmpty{"—"},1436f,y,42f)
        }
        tile(960f,715f,1430f,3f,1f,0x33273052)
        if(report.reviews.isEmpty()){
            text(if(game.cp.idx==game.steps.size)"Повторения не понадобились" else "Повторений пока не было",960f,793f,40f)
        }else{
            text("Повторение",960f,765f,39f,violet)
            report.reviews.forEachIndexed { i,(name,first)->
                val x=960f+(i-report.reviews.lastIndex/2f)*493f
                text(name+if(first)" · сразу" else " · с помощью",x,831f,36f)
            }
        }
        if(report.next.isNotEmpty()){
            tile(732f,920f,1080f,75f,38f,0xffe2f3ef.toInt())
            text("В следующий раз повторим   "+report.next.joinToString("  •  "),732f,918f,35f)
            tile(1500f,920f,390f,75f,38f,ink)
            text("OK   Вернуться",1500f,918f,35f,cream)
            return
        }
        tile(960f,923f,520f,78f,40f,ink)
        text("OK   Вернуться",960f,921f,39f,cream)
    }
    private fun initial(time:Long){
        val r=game.attempted ?: game.round
        val picture=r.step.picture
        val label=game.course.labels.getValue(picture)
        val show=game.family.volume==0 || game.hint>=2 || game.mode==Mode.WRONG || game.round.errors>0
        panel(1110f,425f,880f,299f,r=54f)
        tile(851f,425f,258f,258f,51f,0xffdff4ef.toInt())
        pic(picture,851f,425f,230f,230f)
        if(show)word(picture,1252f,417f,463f,100f)
        else {
            val at=mark(picture)
            val left=label.take(at)
            val right=label.drop(at+1)
            paint.textSize=93f;paint.typeface=font
            val size=93f*min(1f,357f/paint.measureText(left+right))
            paint.textSize=size
            val before=paint.measureText(left);val after=paint.measureText(right)
            val x=1252f-(before+after+91f)/2
            val blank=x+before+46
            if(left.isNotEmpty())text(left,x+before/2,423f,size)
            tile(blank,425f,77f,106f,19f,ink)
            text("?",blank,421f,79f,sun)
            if(right.isNotEmpty())text(right,x+before+91f+after/2,423f,size)
        }
        r.items.forEachIndexed { i,id->
            val focus=i==r.position
            val x=1110f+(i-r.items.lastIndex*.5f)*315
            val ch=game.course.labels.getValue(id)
            val wobble=if(focus && game.attempted!=null && elapsed<.46f)sin(elapsed*31f)*14 else 0f
            val y=744f+if(focus && time-game.bump<135)6f else 0f
            panel(x+wobble,y,239f,187f,focus,46f,letterColor(ch.first()))
            text(ch,x+wobble,y-4,145f,cream)
            if(focus && game.hint==4)star(x+98,y-79,43f,sun)
        }
    }
    fun choices(ok:Boolean,time:Long){
        val r=game.attempted ?: game.round
        val wake=r.step.kind=="wake"
        val balloon=r.step.kind=="balloon"
        val n=r.items.size
        val center=if(n==3)1130f else 1100f
        val gap=if(n==3)424f else 529f
        r.items.forEachIndexed{i,id->
            val focus=game.picture?.let{it==id} ?: (i==r.position)
            val x=center+(i-(n-1)*.5f)*gap
            val y=552f+(if(balloon)sin(time*.003+i).toFloat()*14 else 0f)
            c.save();c.translate(x,y)
            val z=when{ok && focus->1.1f;focus && time-game.bump<135->.96f;focus->1.025f;else->.915f}
            c.scale(z,z)
            val col=letterColor(game.course.labels.getValue(id).first())
            if(focus && game.attempted!=null && elapsed<.46f){
                c.rotate(3f*sin(elapsed*13.65f))
            }
            if(wake){
                panel(0f,0f,549f,486f,true,100f)
                text(game.course.labels.getValue(id),if(ok)-80f else 0f,-34f,336f,col)
                if(ok)text(game.course.labels.getValue(id).lowercase(),130f,14f,175f,col)
                for(dx in listOf(-55f,55f)){
                    if(ok)dot(dx,140f,16f,ink) else tile(dx,140f,55f,13f,7f,ink)
                    tile(dx*2,167f,47f,21f,11f,0xffffa290.toInt())
                }
                if(!ok) text("Z",191f+wave*5,-163f+wave*8,57f,violet)
                else text("⌣",0f,152f,69f)
            }else if(balloon){
                tile(0f,202f,6f,140f,3f,ink)
                tile(0f,150f,63f,48f,13f,col)
                panel(0f,-28f,342f,364f,focus,170f,col)
                text(game.course.labels.getValue(id),0f,-37f,242f,cream)
                dot(-101f,-140f,18f,0x88ffffff.toInt())
            }else {
                panel(0f,0f,354f,383f,focus)
                pic(id,0f,0f,317f,317f)
                if(focus && game.attempted!=null){
                    tile(0f,267f,345f,81f,34f,cream)
                    word(id,0f,263f,304f,55f)
                }
            }
            if(focus && game.picture==null && (ok || game.hint==4)){
                star(147f,-174f,66f,ink);star(147f,-174f,57f,sun)
            }
            c.restore()
        }
    }
    fun car(x:Float,label:String,chosen:Boolean,color:Int){
        for(dx in listOf(-94f,94f)){
            dot(x+dx,717f,52f,ink);dot(x+dx,717f,26f,sun)
        }
        panel(x,534f,314f,277f,chosen,39f,color)
        tile(x,397f,328f,32f,16f,ink)
        text(label,x,541f,if(label.length>1)130f else 170f,cream)
    }
    fun train(ok:Boolean){
        val r=game.attempted ?: game.round
        val s=r.step
        val labels=game.course.labels
        val first=labels.getValue(s.first)
        val moving=ok && game.joining
        tile(1120f,778f,1292f,25f,12f,ink)
        tile(625f,581f,121f,157f,32f,teal);tile(614f,489f,60f,110f,12f,ink)
        dot(609f,716f,50f,ink);dot(609f,716f,25f,sun)
        car(843f,first,ok && !game.readingCar,violet)
        if(moving){
            val duration=if(s.result=="ma") .34f else .43f
            val p=(elapsed/duration).coerceIn(0f,1f)
            val distance=1245f+r.position*390f-1207f
            val x=1207f+distance*(1-p)*(1-p)
            tile((1000f+x-157f)*.5f,653f,x-1157f,18f,9f,ink)
            car(x,labels.getValue(s.target),false,if(r.position==0)blue else red)
            if(p==1f){
                panel(1580f,535f,363f,291f,r=50f)
                star(1580f,468f,62f,sun)
                text(labels.getValue(s.result),1580f,585f,when(labels.getValue(s.result).length){4->84f;3->102f;else->124f})
            }
        }else r.items.forEachIndexed{i,id->
            if(ok && i!=r.position)return@forEachIndexed
            val chosen=r.position==i && (!ok || game.readingCar)
            car(1245f+i*390,labels.getValue(id),chosen,if(i==0)blue else red)
            if(r.position==i && game.hint==4)star(1245f+i*390,316f,50f,sun)
        }
    }
}





