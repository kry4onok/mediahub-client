#!/usr/bin/env python3
"""Extended real Android UI acceptance: filters, conflicts, lost writes and accessibility."""
import argparse
import json
from pathlib import Path
import time
import uuid
import urllib.parse
from android_ui import Android, APP, api, control, prepare_demo_catalog

STATUSES = [('В планах', 'PLANNED'), ('Смотрю', 'IN_PROGRESS'), ('На паузе', 'ON_HOLD'),
            ('Завершено', 'COMPLETED'), ('Брошено', 'DROPPED')]
TYPES = ['Всё', 'Фильмы', 'Сериалы', 'Аниме']


def reveal(ui, label, contains=False):
    for attempt in range(16):
        n = ui.find(label, contains)
        if n is not None and ui.visible(n):
            return n
        ui.scroll(reverse=attempt >= 10)
    raise AssertionError('Unreachable content: ' + label)


def chip(ui, label, options):
    for attempt in range(18):
        root = ui.tree()
        node = ui.find(label, root=root)
        if node is not None and ui.visible(node):
            ui.tap(label)
            root = ui.tree()
            node = ui.find(label, root=root)
            parents = {child: parent for parent in root.iter() for child in parent}
            while node is not None:
                if node.get('selected') == 'true' or node.get('checked') == 'true':
                    return
                node = parents.get(node)
            # A chip is a local/read action, never a repeated mutation.
        rows = [n for n in root.iter('node') if n.get('scrollable') == 'true'
                and any(ui.text(c) in options for c in n.iter('node'))]
        if rows:
            x1,y1,x2,y2 = ui.bounds(min(rows, key=lambda n: ui.bounds(n)[3]-ui.bounds(n)[1]))
            left,right = x1+60,x2-60
            if attempt >= 9: left,right = right,left
            ui.adb('shell','input','swipe',str(right),str((y1+y2)//2),str(left),str((y1+y2)//2),'350')
        else:
            ui.scroll(reverse=attempt >= 12)
    raise AssertionError('Chip selection not confirmed: ' + label)


def origin(ui, address):
    ui.wait('Адрес сервера')
    ui.tap('Проверить соединение')
    ui.wait('Соединение установлено. Каталог доступен')
    if ui.find(address, contains=True) is not None:
        ui.tap('Назад')
    else:
        ui.fill('Адрес сервера',address)
        ui.tap('Использовать этот сервер'); ui.tap('Отмена')
        ui.wait('Адрес сервера')
        ui.tap('Использовать этот сервер'); ui.tap('Сменить сервер')
    ui.wait('Рады видеть вас')


def anonymous(ui):
    ui.adb('shell','am','force-stop',APP)
    ui.adb('shell','am','start','-n',APP+'/.MainActivity')
    time.sleep(2)
    ui.ensure_network_permission(capture=True)
    ui.wait_startup()
    if ui.find('Профиль') is not None:
        ui.tap('Профиль'); ui.tap('Выйти из аккаунта'); ui.tap('Выйти')
    if ui.find('Войти в другой аккаунт') is not None:
        ui.tap('Войти в другой аккаунт')
    ui.wait('Рады видеть вас',timeout=30)


def login(ui,email,password):
    ui.fill('Email',email);ui.fill('Пароль',password);ui.tap('Войти');ui.wait('Каталог',timeout=30)


def search(ui,query,type='Аниме'):
    ui.tap('Каталог');ui.fill('Поиск по названию',query)
    # Genuine IME Done followed by another focus is covered separately below.
    ui.adb('shell','input','keyevent','66')
    chip(ui,type,TYPES)
    media = next(m for m in api('GET','/api/v1/catalog/items?query='+query) if query.lower() in m['title'].lower())
    reveal(ui,media['title'])
    return media


def extended(ui,email,password,token):
    anonymous(ui)
    ui.tap('Подключение');origin(ui,'http://10.0.2.2:8080')
    login(ui,email,password)
    for query,type in [('Interstellar','Фильмы'),('Chernobyl','Сериалы'),('Cowboy','Аниме')]:
        search(ui,query,type)
    ui.fill('Поиск по названию','no-such-after-hours-'+uuid.uuid4().hex)
    ui.wait('Ничего не найдено')
    search(ui,'Cowboy')
    ui.tap('Cowboy Bebop',contains=True);ui.wait('Произведение')
    ui.tap('Добавить в медиатеку');ui.wait('Изменить прогресс и оценку')
    ui.tap('Изменить прогресс и оценку');ui.wait('Ваш прогресс и личная оценка')
    media=next(m for m in api('GET','/api/v1/catalog/items?query=Cowboy') if 'Cowboy Bebop' in m['title'])
    path='/api/v1/library/items/by-media/'+media['id']
    # Test each status with a valid progress: total/total is always completed by the domain.
    for label,code in [STATUSES[i] for i in [1,2,4,3,0]]:
        chip(ui,label,[s[0] for s in STATUSES]);ui.tap('Сохранить изменения');ui.wait('Изменения сохранены')
        assert api('GET',path,token=token)['status']==code
    ui.fill('Ваша оценка','8');ui.tap('Сохранить изменения');ui.wait('Изменения сохранены')
    ui.tap('Убрать оценку');ui.tap('Сохранить изменения');ui.wait('Изменения сохранены')
    assert api('GET',path,token=token)['rating'] is None
    ui.fill('Ваша оценка','8');ui.tap('Назад');ui.wait('Несохранённые изменения');ui.tap('Отмена')
    ui.tap('Назад');ui.tap('Сохранить и выйти');ui.wait('Произведение')
    ui.tap('Назад')
    movie = search(ui,'Interstellar','Фильмы');ui.tap(movie['title']);ui.wait('Произведение')
    ui.tap('Добавить в медиатеку');ui.wait('Изменить прогресс и оценку');ui.tap('Назад');ui.tap('Коллекция')
    ui.tap('Завершить фильм');reveal(ui,'Завершено · 1 из 1')
    movie=next(m for m in api('GET','/api/v1/catalog/items?query=Interstellar') if m['type']=='MOVIE')
    assert api('GET','/api/v1/library/items/by-media/'+movie['id'],token=token)['progress']==1
    ui.tap('Фильтры')
    for label in ['В планах','Смотрю','На паузе','Брошено','Завершено']:
        chip(ui,label,['Все статусы']+[s[0] for s in STATUSES])
        reveal(ui, 'В планах · 0 из 26' if label=='В планах' else 'Завершено · 1 из 1' if label=='Завершено' else 'Здесь пока пусто')
    ui.tap('Сбросить фильтры')
    chip(ui,'Аниме',['Все типы','Аниме','Сериалы','Фильмы'])
    chip(ui,'9+',['Любая']+[str(i)+'+' for i in range(1,11)])
    reveal(ui,'Здесь пока пусто')
    chip(ui,'8+',['Любая']+[str(i)+'+' for i in range(1,11)])
    reveal(ui,'Ваша оценка: 8')
    ui.screenshot('09-filters')
    ui.tap('Сбросить фильтры')
    search(ui,'Cowboy');ui.tap('Cowboy Bebop',contains=True);ui.tap('Изменить прогресс и оценку')
    ui.fill('Ваша оценка','9')
    entry=api('GET',path,token=token);entrypath='/api/v1/library/items/'+entry['id']
    api('PATCH',entrypath,dict(version=entry['version'],status='IN_PROGRESS',progress=4),token=token)
    ui.tap('Сохранить изменения')
    ui.wait('Кто-то изменил запись. Загрузите актуальную версию — ваш ввод сохранится')
    ui.screenshot('10-version-conflict')
    ui.tap('Проверить изменения')
    ui.wait('Загружена актуальная версия. Ваши изменённые поля сохранены; проверьте и сохраните ещё раз')
    ui.tap('Сохранить изменения');ui.wait('Изменения сохранены')
    entry=api('GET',path,token=token);assert entry['rating']==9 and entry['progress']==4
    ui.fill('Ваша оценка','7')
    api('PATCH',entrypath,dict(version=entry['version'],progress=5),token=token)
    ui.tap('Сохранить изменения');ui.wait('Кто-то изменил запись. Загрузите актуальную версию — ваш ввод сохранится')
    api('DELETE',entrypath,token=token,expected=204)
    ui.tap('Проверить изменения')
    ui.wait('Запись удалена другим клиентом. Ваш черновик сохранён на экране; перепишите его перед выходом')
    ui.screenshot('11-remote-delete-draft')
    ui.tap('Назад');ui.tap('Отмена');ui.tap('Назад');ui.tap('Выйти без сохранения')
    ui.tap('Назад');ui.tap('Профиль');ui.tap('Выйти из аккаунта');ui.tap('Выйти');ui.wait('Рады видеть вас')


def review_regression(ui, email, password, token, quick=False):
    media = next(m for m in api('GET', '/api/v1/catalog/items?query=Cowboy') if 'Cowboy Bebop' in m['title'])
    entry = api('POST', '/api/v1/library/items', dict(mediaId=media['id']), token=token, expected=201)
    path = '/api/v1/library/items/' + entry['id']
    api('PATCH', path, dict(version=entry['version'], progress=1 if quick else 4, rating=8), token=token)
    if not quick:
        api('PUT', '/api/v1/library/favorites/'+media['id'], token=token)
    try:
        anonymous(ui)
        ui.tap('Подключение'); origin(ui, 'http://10.0.2.2:18080')
        login(ui, email, password); ui.tap('Коллекция'); ui.wait('Продолжить')
        if quick:
            control('POST', '/rule', dict(mode='slow-drop', method='PATCH', path=path, delay=8))
            ui.tap('+1 серия')
            ui.tap('Каталог'); ui.fill('Поиск по названию', 'Cowboy'); ui.tap(media['title'])
            ui.wait('Произведение')
            root = ui.tree(); node = ui.find('Изменить прогресс и оценку', root=root)
            if node is None or not ui.visible(node):
                reveal(ui, 'Изменить прогресс и оценку'); root = ui.tree(); node = ui.find('Изменить прогресс и оценку', root=root)
            parents = {child: parent for parent in root.iter() for child in parent}
            current = node; disabled = False
            while current is not None:
                disabled = disabled or current.get('enabled') == 'false' or current.get('disabled') == 'true'
                current = parents.get(current)
            assert disabled, 'Same-entry editor must be disabled until exact reconciliation'
            x1,y1,x2,y2 = ui.bounds(node)
            ui.adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
            assert ui.find('Ваш прогресс и личная оценка') is None
            ui.screenshot('18-quick-editor-blocked')
            ui.tap('Назад'); ui.tap('Коллекция'); ui.tap('Проверить прогресс')
            ui.tap('Изменить запись'); ui.wait('Ваш прогресс и личная оценка')
            ui.fill('Ваша оценка', '9'); ui.tap('Сохранить изменения'); ui.wait('Изменения сохранены')
            saved = api('GET', path, token=token)
            assert saved['progress'] == 1 and saved['rating'] == 9
            ui.tap('Назад')
        else:
            control('POST', '/rule', dict(mode='unavailable', method='GET', path='/api/v1/catalog/items/'+media['id']))
            ui.tap('Обновить'); ui.wait('Смотрю · просмотрено частей: 4', timeout=25)
            reveal(ui, 'Ваша оценка: 8'); ui.screenshot('17-metadata-fallback')
            saved = api('GET', path, token=token)
            assert saved['progress'] == 4 and saved['rating'] == 8
            ui.tap('Повторить загрузку названия'); ui.wait('4 из 26 · осталось 22')
            ui.tap('♥ Избранное'); ui.tap('Фильтры'); chip(ui,'Аниме',['Все типы','Аниме','Сериалы','Фильмы'])
            reveal(ui,media['title'])
            control('POST','/rule',dict(mode='unavailable',method='GET',path='/api/v1/catalog/items/'+media['id']))
            ui.tap('Обновить'); ui.wait('Название пока недоступно',timeout=25)
            assert ui.find('Здесь пока пусто') is None
            ui.screenshot('19-favorite-metadata-fallback')
            ui.tap('Повторить загрузку названия'); reveal(ui,media['title'])
        ui.tap('Профиль'); ui.tap('Настройки подключения'); origin(ui, 'http://10.0.2.2:8080')
    finally:
        api('DELETE', path, token=token, expected=204)
        if not quick:
            api('DELETE','/api/v1/library/favorites/'+media['id'],token=token,expected=204)


def latest_event():
    return max([e['id'] for e in control('GET','/state')['events']],default=0)


def writes_since(after,method,path):
    return [e for e in control('GET','/state')['events'] if e['id']>after and e['method']==method and e['path']==path]


def recovery(ui,email,password,token):
    anonymous(ui);ui.tap('Подключение');origin(ui,'http://10.0.2.2:18080')
    login(ui,email,password);ui.tap('Профиль')
    name='Network Android '+uuid.uuid4().hex[:6]
    ui.fill('Имя',name)
    # Reveal before arming so a timeout cannot consume the intended rule.
    node=reveal(ui,'Сохранить имя');x1,y1,x2,y2=ui.bounds(node)
    before=latest_event()
    control('POST','/rule',dict(mode='slow-drop',method='PATCH',path='/api/v1/identity/me',delay=8))
    # Two genuine rapid touches, with no hierarchy lookup between them.
    ui.adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
    ui.adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
    ui.wait('Ответ о сохранении потерян. Сначала проверим имя на сервере',timeout=25)
    assert len(writes_since(before,'PATCH','/api/v1/identity/me'))==1
    ui.screenshot('12-lost-before-write')
    ui.tap('Проверить изменения');ui.wait('На сервере:',contains=True)
    ui.tap('Сохранить имя');ui.wait('Имя сохранено')
    assert api('GET','/api/v1/identity/me',token=token)['displayName']==name
    committed='Lost Android '+uuid.uuid4().hex[:6];ui.fill('Имя',committed)
    before=latest_event();control('POST','/rule',dict(mode='drop-response',method='PATCH',path='/api/v1/identity/me'))
    ui.tap('Сохранить имя');ui.wait('Ответ о сохранении потерян. Сначала проверим имя на сервере')
    ui.tap('Проверить изменения');ui.wait('Сервер подтвердил сохранённое имя')
    events=writes_since(before,'PATCH','/api/v1/identity/me')
    assert len(events)==1 and events[0]['status']==200
    assert api('GET','/api/v1/identity/me',token=token)['displayName']==committed
    ui.screenshot('13-write-recovered')
    ui.tap('Выйти из аккаунта');ui.tap('Выйти');ui.wait('Рады видеть вас')
    ui.tap('Создать аккаунт')
    newemail='android-recovery-'+uuid.uuid4().hex+'@example.com'
    ui.fill('Имя','Recovery Android');ui.fill('Email',newemail);ui.fill('Пароль',password)
    before=latest_event();control('POST','/rule',dict(mode='slow-drop',method='POST',path='/api/v1/identity/register',delay=8))
    ui.tap('Создать аккаунт')
    ui.wait('Ответ о регистрации потерян. Попробуйте войти с этими данными',timeout=25)
    ui.tap('Войти с этими данными')
    ui.wait('Вход не выполнен. Проверьте данные или явно повторите регистрацию; предыдущий результат неизвестен')
    assert len(writes_since(before,'POST','/api/v1/identity/register'))==1
    ui.screenshot('14-registration-recovery')
    ui.tap('Создать аккаунт');ui.wait('Каталог',timeout=30)
    assert len(writes_since(before,'POST','/api/v1/identity/register'))==2
    ui.tap('Профиль');ui.tap('Настройки подключения');origin(ui,'http://10.0.2.2:8080')
    # Changing origins invalidates the old generation and securely stored session.
    ui.adb('shell','am','force-stop',APP);ui.adb('shell','am','start','-n',APP+'/.MainActivity')
    ui.wait('Рады видеть вас',timeout=30)


def accessibility(ui):
    anonymous(ui)
    previous=ui.adb('shell','settings','get','system','font_scale').decode().strip()
    try:
        ui.adb('shell','settings','put','system','font_scale','1.6')
        ui.adb('shell','am','force-stop',APP);ui.adb('shell','am','start','-n',APP+'/.MainActivity')
        ui.wait('Рады видеть вас',timeout=30);ui.tap('Создать аккаунт');ui.tap('Создать аккаунт')
        ui.wait('Имя должно содержать от 2 до 50 символов')
        ui.fill('Имя','Large Android');ui.fill('Email','large-android@example.com');ui.fill('Пароль','MediaHub_UI_2026!')
        reveal(ui,'Создать аккаунт');ui.screenshot('15-large-font-keyboard')
        ui.tap('Уже есть аккаунт? Войти');reveal(ui,'Рады видеть вас')
        ui.screenshot('16-large-font-login')
    finally:
        ui.adb('shell','settings','put','system','font_scale',previous)


def usability(ui,email,password,token):
    media=next(m for m in api('GET','/api/v1/catalog/items?query=Interstellar') if m['type']=='MOVIE')
    api('POST','/api/v1/library/items',dict(mediaId=media['id']),token=token,expected=201)
    anonymous(ui)
    ui.tap('Подключение');origin(ui,'http://10.0.2.2:8080')
    login(ui,email,password)
    ui.tap('В планах');reveal(ui,media['title'])
    ui.wait('Фильтры: все типы · В планах · оценка любая')
    ui.screenshot('23-plans-shortcut')
    ui.tap('Фильтры');chip(ui,'Аниме',['Все типы','Аниме','Сериалы','Фильмы']);ui.tap('Скрыть фильтры')
    ui.wait('Фильтры: Аниме · В планах · оценка любая')
    ui.screenshot('24-readable-filter')
    ui.tap('Фильтры');ui.tap('Сбросить фильтры')
    ui.tap('Каталог');ui.tap('Открыть AniList / TMDB')
    ui.fill('Название для внешнего поиска','Cowboy');ui.tap('Найти во внешнем каталоге')
    try:
        ui.wait('Импортировать Cowboy Bebop',timeout=12)
    except AssertionError:
        assert ui.find('Внешний каталог',contains=True) is not None, 'Read retry requires an observed provider error'
        ui.screenshot('provider-read-error')
        ui.tap('Найти во внешнем каталоге');ui.wait('Импортировать Cowboy Bebop',timeout=25)
    ui.fill('Название для внешнего поиска','Frieren')
    assert ui.find('Импортировать Cowboy Bebop') is None
    ui.fill('Название для внешнего поиска','x');ui.tap('Найти во внешнем каталоге')
    reveal(ui,'Введите от 2 до 100 символов',contains=True)
    assert ui.find('Импортировать Cowboy Bebop') is None
    ui.fill('Название для внешнего поиска','Cowboy')
    assert ui.find('Введите от 2 до 100 символов') is None
    ui.screenshot('25-external-query-reset')
    ui.tap('Назад');ui.tap('Профиль');ui.tap('Выйти из аккаунта');ui.tap('Выйти')




def auth_layout(ui,email,password,token):
    """Native login/registration hierarchy, validation, IME and real authentication."""
    anonymous(ui)
    root=ui.tree()
    parents={child:parent for parent in root.iter() for child in parent}
    def button_bounds(label):
        node=ui.find(label,root=root)
        while node is not None and node.get('clickable')!='true':node=parents.get(node)
        assert node is not None,'Missing button: '+label
        return ui.bounds(node)
    sign_in=button_bounds('Войти')
    sign_up=button_bounds('Создать аккаунт')
    assert abs(sign_in[0]-sign_up[0])<3 and abs(sign_in[2]-sign_up[2])<3
    ui.screenshot('auth-login')
    assert ui.find('Помощь со входом') is None
    ui.tap('Подключение');ui.wait('Адрес сервера');ui.tap('Назад')
    ui.tap('Создать аккаунт');ui.tap('Создать аккаунт')
    ui.wait('Имя должно содержать от 2 до 50 символов')
    ui.fill('Имя','Artem');ui.fill('Email',email);ui.fill('Пароль',password)
    ui.screenshot('auth-registration-keyboard')
    ui.tap('Уже есть аккаунт? Войти')
    ui.tap('Войти');ui.wait('Профиль',timeout=35)
    ui.tap('Профиль');ui.tap('Выйти из аккаунта');ui.tap('Выйти')
    ui.wait('Рады видеть вас');ui.screenshot('auth-login-final')


def tmdb(ui,email,password,token):
    """Real movie and TV searches/imports through the native UI and configured backend."""
    anonymous(ui)
    ui.tap('Подключение');origin(ui,'http://10.0.2.2:8080')
    login(ui,email,password)
    ui.tap('Каталог');ui.tap('Открыть AniList / TMDB')
    options=['Аниме / AniList','Фильмы / TMDB','Сериалы / TMDB']
    for kind,label,query in [('MOVIE',options[1],'Arrival'),('SERIES',options[2],'Severance')]:
        results=api('GET','/api/v1/catalog/external/TMDB?query='+query+'&type='+kind,token=token)
        expected=results[0]
        chip(ui,label,options)
        ui.fill('Название для внешнего поиска',query);ui.tap('Найти во внешнем каталоге')
        reveal(ui,'Импортировать '+expected['title']);ui.screenshot('tmdb-'+kind.lower()+'-search')
        ui.tap('Импортировать '+expected['title']);ui.wait('Открыть импортированную историю',timeout=25)
        saved=next(m for m in api('GET','/api/v1/catalog/items?query='+urllib.parse.quote(expected['title']))
                   if m['provider']=='TMDB' and m['type']==kind and m['externalId'].split(':')[-1]==expected['externalId'].split(':')[-1])
        assert saved['totalUnits']==1 if kind=='MOVIE' else saved['totalUnits']>0
        ui.tap('Открыть импортированную историю');reveal(ui,saved['title'])
        ui.screenshot('tmdb-'+kind.lower()+'-detail');ui.tap('Назад')
    ui.tap('Назад');ui.tap('Профиль');ui.tap('Выйти из аккаунта');ui.tap('Выйти')


def presentation(ui,email,password,token):
    """The same server account and progress previously saved by the native iOS exam scenario."""
    profile=api('GET','/api/v1/identity/me',token=token)
    assert profile['displayName']=='Artem', 'Prepare testExamPresentationWithPersistedCollection first'
    media=next(m for m in api('GET','/api/v1/catalog/items?query=Cowboy') if 'Cowboy' in m['title'])
    saved=api('GET','/api/v1/library/items/by-media/'+media['id'],token=token)
    assert saved['progress']==4 and saved['rating']==8
    anonymous(ui)
    ui.tap('Подключение');origin(ui,'http://10.0.2.2:8080')
    login(ui,email,password)
    ui.wait('Продолжить');ui.wait('4 из 26 · осталось 22')
    ui.tap('Обновить');ui.wait('4 из 26 · осталось 22')
    ui.screenshot('20-exam-collection')
    ui.tap('Профиль');ui.wait('Настройки приложения')
    assert ui.find(email) is None
    ui.screenshot('07-profile')
    ui.tap('Каталог');ui.wait('Найдите свою историю');ui.screenshot('21-exam-catalog')
    ui.tap('Коллекция');ui.wait('Продолжить')


def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('scenario',choices=['extended','recovery','accessibility','metadata','quick','presentation','permission','usability','tmdb','auth-layout'])
    p.add_argument('--serial',default='emulator-5556');p.add_argument('--output',type=Path,default=Path('screens/after-hours/android'))
    args=p.parse_args()
    if not args.serial.startswith('emulator-'):p.error('Requires the dedicated emulator')
    ui=Android(args.serial,args.output)
    try:
        prepare_demo_catalog()
        if args.scenario=='permission':
            ui.adb('shell','am','force-stop',APP)
            ui.adb('shell','pm','revoke',APP,'android.permission.ACCESS_LOCAL_NETWORK')
            ui.adb('shell','pm','clear-permission-flags',APP,'android.permission.ACCESS_LOCAL_NETWORK','user-set','user-fixed')
            anonymous(ui)
            permissions=ui.adb('shell','dumpsys','package',APP).decode()
            assert 'android.permission.ACCESS_LOCAL_NETWORK: granted=true' in permissions
            assert any('system-dialog' in step for step in ui.steps)
            ui.screenshot('22-network-permission-granted')
        elif args.scenario=='accessibility':accessibility(ui)
        else:
            email='reader@mediahub.app' if args.scenario=='presentation' else 'android-'+args.scenario+'-'+uuid.uuid4().hex+'@example.com';password='MediaHub_UI_2026!'
            api('POST','/api/v1/identity/register',dict(email=email,password=password,displayName='Android '+args.scenario),expected=[201,409] if args.scenario=='presentation' else 201)
            token=api('POST','/api/v1/identity/login',dict(email=email,password=password))['accessToken']
            if args.scenario=='auth-layout':
                auth_layout(ui,email,password,token)
            elif args.scenario=='tmdb':
                tmdb(ui,email,password,token)
            elif args.scenario=='usability':
                usability(ui,email,password,token)
            elif args.scenario=='presentation':
                presentation(ui,email,password,token)
            elif args.scenario in ['metadata', 'quick']:
                review_regression(ui, email, password, token, quick=args.scenario=='quick')
            else:
                (extended if args.scenario=='extended' else recovery)(ui,email,password,token)
        print('PASS: Android '+args.scenario+' (real app and backend)',flush=True)
    except Exception:
        ui.screenshot('failure-'+args.scenario)
        raise
    finally:
        (args.output/('steps-'+args.scenario+'.json')).write_text(json.dumps(ui.steps,ensure_ascii=False,indent=2)+'\n')

if __name__=='__main__':main()
