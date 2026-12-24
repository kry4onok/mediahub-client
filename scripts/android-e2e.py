#!/usr/bin/env python3
"""Operate real Android accessibility nodes. Requires the dedicated emulator and live backend.
No app state injection; coordinates come from the current UI hierarchy.
"""
import argparse
from pathlib import Path
import time
import uuid
import xml.etree.ElementTree as ET

from android_ui import Android, APP, api


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', default='emulator-5556')
    parser.add_argument('--output', type=Path, default=Path('screens/after-hours/android'))
    parser.add_argument('--inspect', action='store_true')
    args = parser.parse_args()
    ui = Android(args.serial, args.output)
    if args.inspect:
        print(ET.tostring(ui.tree(), encoding='unicode'))
        return
    if not args.serial.startswith('emulator-'):
        parser.error('Use the dedicated emulator; this scenario creates disposable local accounts')
    email = 'after-hours-android-' + uuid.uuid4().hex + '@example.com'
    password = 'MediaHub_UI_2026!'
    def cowboy():
        ui.tap('Каталог')
        ui.fill('Поиск по названию', 'Cowboy')
        ui.wait('Cowboy Bebop', contains=True)
        ui.tap('Cowboy Bebop', contains=True)
        ui.wait('Произведение')
    try:
        ui.adb('shell', 'am', 'force-stop', APP)
        ui.adb('shell', 'am', 'start', '-n', APP + '/.MainActivity')
        time.sleep(2)
        for label in ['Allow', 'Разрешить']:
            if ui.find(label) is not None:
                ui.tap(label)
        if ui.find('Профиль') is not None:
            ui.tap('Профиль'); ui.tap('Выйти из аккаунта'); ui.tap('Выйти')
        if ui.find('Войти в другой аккаунт') is not None:
            ui.tap('Войти в другой аккаунт')
        ui.wait('Рады видеть вас', timeout=30)
        assert ui.find('Сервер') is None
        ui.screenshot('01-login')
        ui.tap('Помощь со входом'); ui.tap('Настройки подключения')
        ui.wait('Адрес сервера')
        if ui.find('http://10.0.2.2:8080', contains=True) is not None:
            ui.tap('Назад')
        else:
            ui.fill('Адрес сервера', 'http://10.0.2.2:8080')
            ui.tap('Использовать этот сервер'); ui.tap('Сменить сервер')
        ui.wait('Рады видеть вас')
        ui.tap('Создать аккаунт')
        ui.fill('Имя', 'Reader Android')
        ui.fill('Email', email)
        ui.fill('Пароль', password)
        ui.screenshot('02-registration-keyboard')
        ui.tap('Создать аккаунт')
        ui.wait('Каталог', timeout=30)
        token = api('POST', '/api/v1/identity/login', dict(email=email, password=password))['accessToken']
        cowboy()
        media = next(m for m in api('GET', '/api/v1/catalog/items?query=Cowboy') if 'Cowboy Bebop' in m['title'])
        favorite_path = '/api/v1/library/favorites/' + media['id']
        ui.tap('♡ В избранное')
        ui.wait('♥ В избранном · убрать')
        assert api('GET', favorite_path, token=token)['favorite']
        ui.tap('Добавить в медиатеку')
        ui.wait('Изменить прогресс и оценку')
        ui.tap('Изменить прогресс и оценку')
        ui.wait('Ваш прогресс и личная оценка')
        ui.fill('Просмотрено частей', '3')
        ui.fill('Ваша оценка', '8')
        ui.tap('Сохранить изменения'); ui.wait('Изменения сохранены')
        ui.screenshot('03-editor-saved')
        ui.tap('Назад'); ui.tap('Назад'); ui.tap('Коллекция')
        ui.wait('Продолжить')
        ui.tap('+1 серия'); ui.wait('4 из 26 · осталось 22')
        entry = api('GET', '/api/v1/library/items/by-media/' + media['id'], token=token)
        assert entry['progress'] == 4 and entry['rating'] == 8
        ui.screenshot('04-collection')
        ui.tap('♥ Избранное')
        ui.wait('Cowboy Bebop', contains=True)
        ui.tap('Cowboy Bebop', contains=True)
        ui.tap('Изменить прогресс и оценку')
        ui.tap('Удалить из медиатеки'); ui.tap('Отмена')
        ui.tap('Удалить из медиатеки'); ui.tap('Удалить')
        ui.wait('Добавить в медиатеку')
        assert api('GET', favorite_path, token=token)['favorite']
        ui.screenshot('05-favorite-without-progress')
        ui.adb('shell', 'am', 'force-stop', APP)
        ui.adb('shell', 'am', 'start', '-n', APP + '/.MainActivity')
        ui.wait('Каталог', timeout=30)
        cowboy()
        ui.wait('♥ В избранном · убрать')
        ui.tap('♥ В избранном · убрать'); ui.wait('♡ В избранное')
        assert not api('GET', favorite_path, token=token)['favorite']
        ui.tap('Назад'); ui.tap('Открыть AniList / TMDB')
        ui.fill('Название для внешнего поиска', 'Cowboy')
        ui.tap('Найти во внешнем каталоге')
        ui.wait('Импортировать Cowboy Bebop', timeout=25)
        ui.tap('Импортировать Cowboy Bebop')
        ui.wait('История уже в каталоге. Теперь можно добавить прогресс или избранное')
        ui.screenshot('06-live-anilist')
        ui.tap('Открыть импортированную историю')
        ui.wait('Cowboy Bebop', contains=True)
        ui.tap('Назад'); ui.tap('Назад'); ui.tap('Профиль')
        ui.fill('Имя', 'After Hours Android')
        ui.tap('Сохранить имя'); ui.wait('Имя сохранено')
        assert api('GET', '/api/v1/identity/me', token=token)['displayName'] == 'After Hours Android'
        ui.screenshot('07-profile')
        ui.tap('Выйти из аккаунта'); ui.tap('Отмена')
        ui.tap('Выйти из аккаунта'); ui.tap('Выйти')
        ui.wait('Рады видеть вас')
        ui.adb('shell', 'am', 'force-stop', APP)
        ui.adb('shell', 'am', 'start', '-n', APP + '/.MainActivity')
        ui.wait('Рады видеть вас', timeout=30)
        ui.screenshot('08-logout-persisted')
        print('Android core journey passed against real REST; see screenshots and steps.json')
    except Exception:
        ui.screenshot('failure')
        raise
    finally:
        ui.record()



if __name__ == '__main__':
    main()
