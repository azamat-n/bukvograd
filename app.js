const get = id => document.getElementById(id);
const voice = new Audio();
function say(id) {
  voice.pause();
  voice.src = 'media/' + id + '.wav';
  voice.play().catch(e => {
    if (e.name !== 'AbortError') get('feedback').textContent = 'Звук недоступен. Вопрос можно прочитать на экране.';
  });
}
get('cat').onclick = () => say('intro');
const rounds = [
  ['А','hunta','arch',[['rod','Удочка'],['owl','Сова'],['arch','Арка']]],
  ['М','huntm','mouse',[['mouse','Мышь'],['duck','Утка'],['cheese','Сыр']]],
  ['С','hunts','elephant',[['car','Машина'],['elephant','Слон'],['stork','Аист']]],
  ['О','hunto','island',[['mak','Мак'],['rod','Удочка'],['island','Остров']]],
  ['У','huntu','duck',[['hoop','Обруч'],['duck','Утка'],['owl','Сова']]]
];
let round = 0;
function render() {
  const [letter, cue, answer, items] = rounds[round];
  get('question').textContent = 'Что начинается со звука ' + letter + '?';
  get('score').textContent = 'Задание ' + (round+1) + ' из ' + rounds.length;
  get('speak').onclick = () => say(cue);
  get('feedback').textContent = 'Выбери картинку';
  get('next').hidden = true;
  get('choices').replaceChildren();
  for (const [id,label] of items) {
    const btn = document.createElement('button');
    const img = document.createElement('img');
    img.src='media/'+id+'.png';
    img.alt='';
    btn.append(img,label);
    btn.onclick=()=>{
      if (!get('next').hidden) return;
      if (id !== answer) {
        btn.classList.add('no');
        get('feedback').textContent = label+' начинается со звука '+label[0]+'. Попробуй ещё раз!';
        return;
      }
      btn.classList.add('yes');
      say('nice');
      const final = round === rounds.length-1;
      get('feedback').textContent = final ? '★ Все пять заданий пройдены!' : '★ Верно! '+label+' начинается со звука '+letter+'.';
      get('next').textContent = final ? 'Ещё раз ↻' : 'Дальше →';
      get('next').hidden=false;
      get('next').focus({preventScroll:true});
    };
    get('choices').append(btn);
  }
}
get('next').onclick=()=>{
  round=(round+1)%rounds.length;
  render();
  get('choices').firstElementChild.focus({preventScroll:true});
  say(rounds[round][1]);
};
get('choices').onkeydown=e=>{
  if (!['ArrowLeft','ArrowRight'].includes(e.key)) return;
  e.preventDefault();
  (e.key==='ArrowRight' ? e.target.nextElementSibling : e.target.previousElementSibling)?.focus();
};
render();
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
