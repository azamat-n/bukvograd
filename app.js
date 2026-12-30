// Copyright © 2026 Azamat Nugmanov. See LICENSE.txt.
const get = id => document.getElementById(id);
const {alphabet, chapters, groups, words, letters, syllables} = course;
const label = {...words, ...letters, ...syllables};
const special = {j:'exJ', y:'exY', soft:'exSoft', hard:'exHard'};
const named = id => ({m:'lettersM', s:'lettersS'})[id] || id;
const text = (id, value) => get(id).textContent = value;
const voice = new Audio();
let generation = 0;
function say(...ids) {
  const token = ++generation;
  voice.pause();
  voice.onended = null;
  function play() {
    if (token !== generation || !ids.length) return;
    voice.src = 'media/voice/' + ids.shift() + '.wav';
    voice.onended = play;
    voice.play().catch(() => {
      if (token === generation) text('feedback','Не удалось включить звук. Нажмите «Повторить».');
    });
  }
  play();
}
get('cat').onclick = () => say('intro');

function shuffle(list) {
  const a = [...list];
  for (let i=a.length-1;i>0;i--) {
    const j = Math.floor(Math.random()*(i+1));
    [a[i],a[j]] = [a[j],a[i]];
  }
  return a;
}
function options(answer, pool) {
  const others = shuffle(pool.filter(id=>label[id] !== label[answer])).slice(0,2);
  return shuffle([answer,...others]);
}

// The first chapter introduces five letters. The other seven use four each.
const firstRails = [
  [['m','a','ma'],['m','u','mu'],['s','o','so'],['m','o','mo'],['s','a','sa'],['s','u','su']],
  [['a','u','au'],['so','m','som'],['ma','ma','mama'],['u','a','ua'],['u','m','um'],
   ['sa','m','sam'],['a','m','am'],['u','s','us']]
];
function makeLesson(index, run) {
  const group = chapters[index];
  const cards = group.map(id=>shuffle(groups[id]));
  const steps = [];
  function add(kind,i) {
    const id = group[i];
    const picture = cards[i][kind==='initial'?1:0];
    const known = group.filter(k=>steps.some(s=>s.kind==='wake' && s.id===k));
    const s = {kind,id};
    if (kind==='wake') s.examples = cards[i].slice(0,3);
    if (kind==='hunt') {
      const other = Object.keys(words).filter(k=>special[id] ?
        !words[k].includes(letters[id]) : !words[k].startsWith(letters[id]));
      s.answer = picture;
      s.items = options(picture,other);
    }
    if (kind==='initial' || kind==='balloon') {
      if (kind==='initial') s.picture = picture;
      s.answer = id;
      s.items = options(id,known);
    }
    steps.push(s);
  }
  const route = index===0 ?
    'w0 w1 b1 h0 b0 h1 w2 h2 b2 w3 h3 i3 w4 h4 b4 i4' :
    'w0 w1 b1 h0 b0 h1 w2 i0 b2 h2 w3 i1 h3 b3 i2 i3';
  const tasks = route.split(' ');
  if (index===0) {
    const slot = [11,14,8][run%3];
    tasks[11] = 'b3';
    tasks[slot] = 'i'+tasks[slot][1];
    tasks[15] = 'i'+[4,0,1,2,3,0][run%6];
  }
  for (const [type,i] of tasks) {
    add(({w:'wake',b:'balloon',h:'hunt',i:'initial'})[type],Number(i));
  }
  const rails = index===0 ? firstRails : course.rails[index-1];
  rails.forEach((tasks,k)=>{
    for (let i=0;i<3;i++) {
      const [first,answer,id] = tasks[(run*3+i)%tasks.length];
      const pool = !k ? ['a','o','u','i'] : letters[answer] ?
        ['m','s','n','t','k'] : ['ma','mo','mu','sa','so','su'];
      steps.push({kind:k?'word':'unit',first,answer,id,items:options(answer,pool)});
    }
  });
  return {steps, run, pos:0, difficult:[]};
}

const key = 'bukvograd.course.1';
let saved = {}, current, lesson, cue, solved, mistakes;
function noStorage() { text('storage','Закладки доступны до закрытия страницы.'); }
try { saved = JSON.parse(localStorage.getItem(key)) || {}; } catch { noStorage(); }
function save() {
  try { localStorage.setItem(key,JSON.stringify(saved)); } catch { noStorage(); }
}
function button(parent, title, action, picture) {
  const b = document.createElement('button');
  if (picture) {
    const img = new Image();
    img.src = 'media/'+picture+'.png';
    img.alt = '';
    b.append(img);
  }
  b.append(title);
  b.onclick = action;
  get(parent).append(b);
  return b;
}
function menu() {
  say();
  get('activity').hidden = true;
  get('menu').hidden = false;
  get('lessons').replaceChildren();
  chapters.forEach((group,i)=>{
    const state = saved[i];
    const status = state?.done ? '★ Пройдено' : state ? 'Продолжить · '+(state.pos+1) : 'Начать →';
    const b = button('lessons',group.map(k=>letters[k]).join(' '),()=>start(i),groups[group[0]][0]);
    const n = document.createElement('small');
    n.textContent = 'Занятие '+(i+1);
    b.prepend(n);
    const sub = document.createElement('span');
    sub.textContent = status;
    b.append(sub);
    if (state?.done) b.classList.add('done');
  });
}
function focusPlay() {
  const first = get('choices').firstElementChild || get('next');
  first.focus({preventScroll:true});
  if (get('school').getBoundingClientRect().top < 0 ||
      get('school').getBoundingClientRect().bottom > innerHeight)
    get('school').scrollIntoView({block:'start',behavior:'instant'});
}
function openPanel(mode, title, score, sounds) {
  get('menu').hidden = true;
  get('activity').hidden = false;
  get('choices').className = mode;
  get('choices').replaceChildren();
  get('example').replaceChildren();
  text('question',title);
  text('feedback','');
  text('score',score);
  get('next').hidden = true;
  get('progress').hidden = true;
  cue = sounds;
  say(...cue);
}
function start(i) {
  current = i;
  lesson = saved[i];
  if (!lesson || lesson.done) lesson = saved[i] = makeLesson(i,lesson ? lesson.run+1 : 0);
  save();
  render();
}
function render() {
  const {pos,steps} = lesson;
  const s = steps[pos];
  const {kind,id,picture,first} = s;
  solved = false;
  mistakes = 0;
  const ch = label[id];
  const inside = !!special[id];
  const prompts = {
    wake:['Знакомься с буквой '+ch,[named(id),...(inside?[special[id]]:[]),...(s.examples||[])]],
    balloon:['Найди букву '+ch,['pickLetter',named(id)]],
    hunt:[inside?'Где спряталась буква '+ch+'?':'Что начинается на '+ch+'?',[inside?'inside':'startsWith',named(id)]],
    initial:['Какой буквы не хватает?',['hidden',picture]],
    unit:['Собери слог «'+ch+'»',['makeUnit',id]],
    word:['Собери слово «'+ch+'»',['makeWord',id]]
  };
  const [title,sounds] = prompts[kind];
  openPanel(kind,title,(pos>=22?'Повторение':'Занятие '+(current+1))+' · '+(pos+1)+' / '+steps.length,sounds);
  const bar = get('progress');
  bar.hidden = false;
  bar.max = steps.length;
  bar.value = pos+1;
  if (picture) {
    const img = new Image();
    img.src = 'media/'+picture+'.png';
    img.alt = words[picture];
    get('example').append(img,words[picture].replace(ch,'_'));
  }
  if (first) text('example',label[first]+' + ?');
  if (kind==='wake') {
    for (const k of s.examples) button('choices',words[k],()=>say(k),k);
    text('feedback','Нажми на картинку, чтобы услышать слово');
    ready();
  } else {
    for (const k of s.items) {
      const b = button('choices',label[k],()=>answer(s,k,b),kind==='hunt'?k:null);
    }
  }
  focusPlay();
}
function ready() {
  solved = true;
  text('next',lesson.pos+1===lesson.steps.length?'Итоги ★':'Дальше →');
  get('next').hidden = false;
}
function answer(s,k,b) {
  if (solved) return;
  if (k!==s.answer) {
    b.classList.add('no');
    mistakes++;
    if (mistakes===1 && lesson.pos<22 && lesson.difficult.length<3 && !lesson.difficult.includes(lesson.pos)) {
      lesson.difficult.push(lesson.pos);
      lesson.steps.push({...s, items:shuffle(s.items)});
      save();
    }
    text('feedback','Попробуй ещё раз!');
    if (mistakes>=2) get('choices').children[s.items.indexOf(s.answer)].classList.add('hint');
    say(k,'again',...cue);
    return;
  }
  b.classList.add('yes');
  const result = s.first ? label[s.first]+' + '+label[k]+' = '+label[s.id] : label[s.picture||k];
  text('feedback','★ Верно! '+result);
  say('nice',...(s.first ? [s.first,k,s.id] : [k,...(s.picture?[s.picture]:[])]));
  ready();
  get('next').focus({preventScroll:true});
}
get('next').onclick = () => {
  if (lesson.done) return start((current+1)%chapters.length);
  lesson.pos++;
  if (lesson.pos<lesson.steps.length) {
    save();
    return render();
  }
  lesson.done = true;
  save();
  openPanel('finish','Звезда твоя!','Занятие '+(current+1)+' пройдено',['win']);
  text('example','★');
  const review = lesson.difficult.map(i=>label[lesson.steps[i].id]);
  text('feedback',review.length?'Повторили вместе с Тучей — '+review.join(', '):'Все задания с первого раза!');
  text('next',current===7?'К первому занятию →':'Следующее занятие →');
  get('next').hidden = false;
  focusPlay();
};

function album(id) {
  openPanel('album','Буква '+letters[id],'Азбука · '+(alphabet.indexOf(id)+1)+' / 33',[named(id)]);
  for (const k of groups[id]) button('choices',words[k],()=>say(k),k);
  button('example','←',()=>turn(-1)).setAttribute('aria-label','Предыдущая буква');
  button('example','Все буквы',grid);
  button('example','→',()=>turn(1)).setAttribute('aria-label','Следующая буква');
  function turn(d) { album(alphabet[(alphabet.indexOf(id)+d+alphabet.length)%alphabet.length]); }
  focusPlay();
}
function grid() {
  openPanel('grid','Выбери букву','Азбука',['pickPage']);
  for (const id of alphabet) button('choices',letters[id],()=>album(id));
  focusPlay();
}
get('alphabet').onclick = grid;
get('speak').onclick = () => say(...cue);
get('back').onclick = () => {
  menu();
  get('lessons').children[current||0].focus({preventScroll:true});
  get('school').scrollIntoView({block:'start',behavior:'instant'});
};
get('school').onkeydown = e => {
  if (e.key==='Escape' && !get('activity').hidden) return get('back').click();
  if (!['ArrowLeft','ArrowRight','ArrowUp','ArrowDown'].includes(e.key)) return;
  const row = e.target.parentElement;
  if (!['lessons','choices'].includes(row.id)) return;
  e.preventDefault();
  const buttons = Array.from(row.children);
  const cols = buttons.filter(b=>b.offsetTop===buttons[0].offsetTop).length;
  const shift = {ArrowLeft:-1,ArrowRight:1,ArrowUp:-cols,ArrowDown:cols}[e.key];
  buttons[buttons.indexOf(e.target)+shift]?.focus();
};
menu();
const slides=[
  ['grid','Выбираем букву','Все 33 буквы доступны сразу. В «Азбуке» ребёнок выбирает букву стрелками и открывает её кнопкой OK.'],
  ['album','Листаем картинки','К каждой букве подобраны три или пять картинок. Туча произносит слово, а кнопка OK повторяет его.'],
  ['hunt','Слушаем первый звук','Туча называет звук. Нужно найти картинку, название которой с него начинается. При ошибке Туча подскажет.'],
  ['word','Ищем пропущенную букву','Ребёнок смотрит на картинку и выбирает букву, которой не хватает в слове.'],
  ['train','Собираем слова','В «Слоговом поезде» слоги едут в вагончиках. Из двух вагончиков «МА» получается слово «МАМА».'],
  ['report','Смотрим итоги','После занятия видно, где ребёнок справился сам, а где понадобилась помощь. Трудные задания вернутся на повторение.']
];
let slide=0;
function show(delta){
  slide=(slide+delta+slides.length)%slides.length;
  const [id,title,desc]=slides[slide];
  get('screen').src='media/screen-'+id+'.png';
  get('screen').alt=title+' — экран игры';
  get('number').textContent=(slide+1)+' / '+slides.length;
  get('title').textContent=title;
  get('desc').textContent=desc;
}
get('prev').onclick=()=>show(-1);
get('forward').onclick=()=>show(1);
show(0);
