#!/usr/bin/env python3
"""Local Yandex ID device-flow probe. No Kinopoisk playback claims.
Python 3.9+, standard library only. Secrets stay in this process.
"""
import base64
import getpass
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import warnings

DEVICE = "https://oauth.yandex.ru/device/code"
TOKEN = "https://oauth.yandex.ru/token"
VERIFY = "https://oauth.yandex.ru/device"
INFO = "https://login.yandex.ru/info?format=json"
SCOPE = "login:info"
MAX_BODY = 128 * 1024
ERRORS = {
    "authorization_pending", "slow_down", "access_denied", "expired_token",
    "invalid_client", "invalid_request", "invalid_grant", "invalid_scope",
    "unauthorized_client", "unsupported_grant_type", "bad_verification_code",
}

class ProbeError(Exception):
    pass

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def request(url, fields=None, authorization=None, timeout=15):
    if url not in (DEVICE, TOKEN, INFO):
        raise ProbeError("Недопустимый адрес.")
    headers = {"Accept": "application/json"}
    data = None
    if fields is not None:
        data = urllib.parse.urlencode(fields).encode("ascii")
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    if authorization:
        headers["Authorization"] = authorization
    req = urllib.request.Request(url, data=data, headers=headers)
    # Do not forward credentials to redirects or use environment-defined proxies.
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    try:
        try:
            response = opener.open(req, timeout=timeout)
        except urllib.error.HTTPError as error:
            response = error
        with response as r:
            status = r.getcode()
            raw = r.read(MAX_BODY + 1)
        if len(raw) > MAX_BODY:
            raise ProbeError("Слишком большой ответ.")
        try:
            body = json.loads(raw)
        except (ValueError, UnicodeError):
            body = {}
        if not isinstance(body, dict):
            body = {}
        return status, body
    except (OSError, urllib.error.URLError, TimeoutError):
        raise ProbeError("Ошибка HTTPS или сети. Проверьте соединение.") from None

def safe_error(stage, status, body):
    code = body.get("error")
    code = code if isinstance(code, str) and code in ERRORS else "unknown_error"
    return ProbeError(f"{stage}: HTTP {status}, {code}. Ответ и токены не выводятся.")

def field(body, name, maximum=8192):
    val = body.get(name)
    if not isinstance(val, str) or not val or len(val) > maximum or any(ord(c) < 33 or ord(c) > 126 for c in val):
        raise ProbeError("Некорректный ответ OAuth.")
    return val

def seconds(body, name, maximum):
    val = body.get(name)
    if type(val) is not int or not 1 <= val <= maximum:
        raise ProbeError("Некорректный интервал OAuth.")
    return val

def run(client_id, client_secret, http=request, clock=time.monotonic, sleep=time.sleep, report=print):
    status, device = http(DEVICE, {"client_id": client_id, "scope": SCOPE})
    if status != 200:
        raise safe_error("DEVICE_CODE", status, device)
    device_code = field(device, "device_code", 1024)
    user_code = field(device, "user_code", 32)
    if not re.fullmatch(r"[A-Za-z0-9-]+", user_code) or device.get("verification_url") != VERIFY:
        raise ProbeError("Неожиданный код или адрес подтверждения.")
    interval = seconds(device, "interval", 600)
    deadline = clock() + seconds(device, "expires_in", 1800)
    report("Откройте " + VERIFY + " на телефоне и введите код: " + user_code)
    report("Проверьте название KinoLite RS и подтвердите только доступ к профилю.")
    auth = "Basic " + base64.b64encode((client_id + ":" + client_secret).encode()).decode("ascii")
    while clock() + interval < deadline:
        sleep(interval)
        if clock() >= deadline:
            break
        status, body = http(TOKEN, {"grant_type": "device_code", "code": device_code}, auth)
        if status == 200:
            token = field(body, "access_token")
            if str(body.get("token_type", "")).lower() != "bearer":
                raise ProbeError("Неожиданный тип токена.")
            report("YANDEX_OAUTH: PASS")
            # Scope is optional in Yandex's token response. No entitlement inferred.
            if "scope" in body:
                scopes = body["scope"]
                if not isinstance(scopes, str) or SCOPE not in scopes.split():
                    raise ProbeError("Не предоставлено право login:info.")
            status, profile = http(INFO, authorization="OAuth " + token)
            if status != 200:
                raise safe_error("YANDEX_PROFILE", status, profile)
            field(profile, "id", 256)
            report("YANDEX_PROFILE: PASS")
            report("KINOPOISK_CATALOG: NOT_TESTED (нет разрешённого API)")
            report("KINOPOISK_PLAYBACK: NOT_TESTED (нет разрешённого API)")
            return
        if status == 400 and body.get("error") == "authorization_pending":
            continue
        if status in (400, 429) and body.get("error") == "slow_down":
            interval += 5
            continue
        raise safe_error("TOKEN", status, body)
    raise ProbeError("Код истёк. Запустите проверку заново.")

def self_test():
    class Fake:
        def __init__(self, replies):
            self.now = 0
            self.replies = iter(replies)
            self.calls = []
            self.messages = []
        def http(self, url, fields=None, authorization=None):
            self.calls.append((url, fields, authorization, self.now))
            return next(self.replies)
        def sleep(self, n):
            self.now += n
        def probe(self):
            run("test", "secret", self.http, lambda: self.now, self.sleep, self.messages.append)
    device = (200, {"device_code": "opaque", "user_code": "ABC123",
        "verification_url": VERIFY, "interval": 5, "expires_in": 60})
    token = (200, {"access_token": "fake-secret-token", "token_type": "bearer", "scope": SCOPE})
    pending = (400, {"error": "authorization_pending"})
    slow = (400, {"error": "slow_down"})
    f = Fake([device, pending, slow, token, (200, {"id": "fake-id"})])
    f.probe()
    assert [c[3] for c in f.calls] == [0,5,10,20,20]
    assert f.calls[-1][2] == "OAuth fake-secret-token"
    assert f.calls[1][1] == {"grant_type":"device_code", "code":"opaque"}
    assert "YANDEX_PROFILE: PASS" in f.messages
    assert "fake-secret-token" not in "\n".join(f.messages)
    assert "fake-id" not in "\n".join(f.messages)
    for replies in ([device, (400, {"error": "access_denied", "error_description": "secret"})],
                    [device, token, (403, {})],
                    [(200, dict(device[1], verification_url="https://example.org"))],
                    [(200, dict(device[1], expires_in=5))]):
        f = Fake(replies)
        try:
            f.probe()
        except ProbeError as e:
            assert "YANDEX_PROFILE: PASS" not in f.messages
            assert "secret" not in str(e)
        else:
            raise AssertionError("Unexpected success")
    print("Self-test: 5 scenarios PASS (no network calls).")

def main():
    if sys.argv[1:] == ["--self-test"]:
        self_test()
        return 0
    if len(sys.argv) != 1 or not sys.stdin.isatty():
        print("Запустите в интерактивном терминале; секрет не передавайте через аргументы.")
        return 2
    try:
        client_id = input("Client ID собственного приложения: ").strip()
        with warnings.catch_warnings():
            warnings.simplefilter("error", getpass.GetPassWarning)
            secret = getpass.getpass("Client secret (скрытый ввод): ").strip()
        if not re.fullmatch(r"[A-Za-z0-9_-]{1,256}", client_id) or not re.fullmatch(r"[A-Za-z0-9_-]{1,512}", secret):
            raise ProbeError("Проверьте идентификатор и секрет собственного приложения.")
        run(client_id, secret)
        return 0
    except (ProbeError, getpass.GetPassWarning) as error:
        print(str(error) if isinstance(error, ProbeError) else "Скрытый ввод недоступен. Остановка.")
        return 1
    except (KeyboardInterrupt, EOFError):
        print("\nПроверка отменена.")
        return 130

if __name__ == "__main__":
    sys.exit(main())
