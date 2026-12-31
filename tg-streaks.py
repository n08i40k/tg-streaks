import base64
import lzma
import os
import threading
import traceback
from typing import Callable, Optional, cast

from java import dynamic_proxy
from android.util import Log
from android.webkit import ValueCallback
from android_utils import copy_to_clipboard, run_on_ui_thread
from base_plugin import BasePlugin
from client_utils import get_last_fragment
from dalvik.system import InMemoryDexClassLoader
from java.lang import Boolean, Class, Runnable, String, Throwable
from java.nio import ByteBuffer
from org.telegram.messenger import ApplicationLoader, LocaleController
from org.telegram.messenger.browser import Browser
from org.telegram.ui.ActionBar import AlertDialog
from typing_extensions import Any
from ui.bulletin import BulletinHelper

# fmt: off

__id__ = "tg-streaks"
__name__ = "Streaks"
__description__ = "Аналог стриков TikTok для Telegram"
__author__ = "@n08i40k_extera & @RoflPlugins"
__version__ = "2.25.0"
__icon__ = "tiktok_streak/4"
__min_version__ = "12.1.1"

# Core constants

DEBUG_MODE = False
LOGCAT_TAG = __id__

JVM_PLUGIN_CLASS = "ru.n08i40k.streaks.Plugin"
DEX_BLOCK = ("# === EMBEDDED DEX BEGIN ===", "# === EMBEDDED DEX END ===")

PLUGIN_CHAT_TG_URL = "tg://resolve?domain=n08i40k_extera_chat"


I18N_DIALOGS: dict[str, dict[str, str]] = {
    'dialog.assets_damaged.message': {'en': '{filename} is missing from the plugin file or is damaged.\nReinstall the plugin.', 'ru': '{filename} отсутствует в файле плагина или повреждён.\nПереустановите плагин.'},
    'dialog.assets_damaged.ok': {'en': 'OK', 'ru': 'Ок'},
    'dialog.assets_damaged.title': {'en': 'Plugin file is damaged', 'ru': 'Файл плагина повреждён'},
    'dialog.load_crash.message': {'en': "tg-streaks failed to load at stage '{stage}'.\n\nA crash report has been copied to the clipboard — you can send it to the plugin's chat.", 'ru': 'Не удалось загрузить tg-streaks на этапе «{stage}».\n\nОтчёт скопирован в буфер обмена — вы можете отправить его в чат плагина.'},
    'dialog.load_crash.ok': {'en': 'OK', 'ru': 'Ок'},
    'dialog.load_crash.open_chat': {'en': 'Open chat', 'ru': 'Открыть чат'},
    'dialog.load_crash.title': {'en': 'Plugin load failed', 'ru': 'Не удалось загрузить плагин'},
}

I18N_STRINGS: dict[str, dict[str, str]] = {
    **I18N_DIALOGS,
}

# fmt: on


class EmbeddedAssetError(Exception):
    """Ошибка связанная с отсутствием или повреждением ассетов"""


def _plugin_path() -> str:
    candidates: list[str] = []

    own_file = globals().get("__file__")
    if isinstance(own_file, str) and own_file:
        candidates.append(own_file)

    plugins_dir_getter = globals().get("get_plugins_dir")
    if callable(plugins_dir_getter):
        try:
            candidates.append(os.path.join(plugins_dir_getter(), f"{__id__}.py"))
        except Exception:
            pass

    for path in candidates:
        if os.path.isfile(path):
            return path

    raise EmbeddedAssetError("plugin source not found")


def _read_dex(path: str) -> bytes:
    """Читает classes.dex, вшитый в файл плагина блоком base64-комментариев со сжатием LZMA"""

    begin, end = DEX_BLOCK
    payload = bytearray()
    decompressor = lzma.LZMADecompressor()
    collecting = False
    completed = False

    try:
        with open(path, "r", encoding="utf-8") as source:
            for line in source:
                stripped = line.strip()

                if not collecting:
                    collecting = stripped == begin
                    continue

                if stripped == end:
                    completed = True
                    break

                if stripped.startswith("#"):
                    chunk = base64.b64decode(stripped[1:].strip())
                    payload += decompressor.decompress(chunk)
    except (OSError, EOFError, ValueError, lzma.LZMAError) as e:
        raise EmbeddedAssetError(f"failed to decode embedded classes.dex: {e}") from e

    if not completed or not payload or not decompressor.eof:
        raise EmbeddedAssetError("embedded classes.dex is missing or truncated")

    return bytes(payload)


def _format_exception(exception: BaseException) -> str:
    # у Java-исключения полезная часть в Java-стеке и его цепочке причин
    if isinstance(exception, Throwable):
        try:
            return str(Log.getStackTraceString(exception))
        except Exception:
            pass

    return "".join(
        traceback.format_exception(type(exception), exception, exception.__traceback__)
    )


class TgStreaksPlugin(BasePlugin):
    """Загружает DEX, вшитый в файл плагина, и передаёт ему управление"""

    _load_lock = threading.Lock()

    klass: Optional[Class] = None

    # логи текущей загрузки, попадают в отчёт о падении
    _load_log: Optional[list[str]] = None

    def log(self, message: Any):
        text = str(message)
        super().log(text)

        if self._load_log is not None:
            self._load_log.append(text)

        try:
            Log.i(cast("String", LOGCAT_TAG), cast("String", text))
        except Exception:
            pass

    def log_exception(self, message: str, exception: BaseException):
        summary = str(exception).splitlines()[0] if str(exception) else ""
        self.log(f"{message}: {summary}")

        for line in _format_exception(exception).splitlines():
            if line.strip():
                self.log(line)

    def _show_error(self, message: str):
        run_on_ui_thread(lambda: BulletinHelper.show_error(message))

    def _t(self, key: str, **kwargs: Any) -> str:
        try:
            lang = str(LocaleController.getInstance().getCurrentLocale().getLanguage())
        except Exception:
            lang = "en"

        values = I18N_STRINGS.get(key, {})
        text = values.get(lang) or values.get("en") or key

        try:
            return text.format(**kwargs)
        except Exception:
            return text

    def _show_dialog(
        self,
        key: str,
        message: str,
        action: Optional[tuple[str, Callable[[Any], None]]] = None,
    ):
        """Показывает диалог с текстами `{key}.*`, а без UI-контекста — bulletin"""

        def show():
            try:
                fragment = get_last_fragment()
            except Exception:
                fragment = None

            if fragment is None:
                self._show_error(message)
                return

            try:
                builder = (
                    AlertDialog.Builder(fragment.getContext())
                    .setTitle(String(self._t(f"{key}.title")))
                    .setMessage(String(message))
                )
                ok = String(self._t(f"{key}.ok"))

                if action is None:
                    builder.setPositiveButton(ok, None)  # ty:ignore[invalid-argument-type]
                else:
                    label, callback = action

                    class ActionClickListener(
                        dynamic_proxy(AlertDialog.OnButtonClickListener)
                    ):
                        def onClick(self, _dialog: AlertDialog, _which: int) -> None:  # ty: ignore[invalid-method-override]
                            callback(fragment)

                    builder.setPositiveButton(String(label), ActionClickListener())
                    builder.setNegativeButton(ok, None)  # ty:ignore[invalid-argument-type]

                fragment.showDialog(builder.create())
            except Exception as e:
                self.log_exception(f"Failed to show {key} dialog", e)
                self._show_error(message)

        run_on_ui_thread(show)

    def _open_plugin_chat(self, fragment: Any):
        try:
            Browser.openUrl(fragment.getParentActivity(), String(PLUGIN_CHAT_TG_URL))
        except Exception as e:
            self.log_exception("Failed to open plugin chat", e)

    def _handle_load_failure(self, stage: str, exception: BaseException):
        self.log_exception(f"Plugin load failed ({stage})", exception)

        logs = "\n".join(self._load_log or [])
        report = (
            f"#load_crash\n\n"
            f"Stage: `{stage}`\n"
            f"Plugin version: `{__version__}`\n\n"
            f"Error:\n```\n{_format_exception(exception).strip()}\n```\n\n"
            f"Log:\n```\n{logs}\n```"
        )

        try:
            copy_to_clipboard(report)
        except Exception as e:
            self.log_exception("Failed to copy load-crash report to clipboard", e)

        self._show_dialog(
            "dialog.load_crash",
            self._t("dialog.load_crash.message", stage=stage),
            (self._t("dialog.load_crash.open_chat"), self._open_plugin_chat),
        )

    def _inject(self, klass: Class) -> bool:
        build_date = klass.getDeclaredMethod(String("getBuildDate")).invoke(None)
        self.log(f"Loading JVM plugin {build_date}")

        ref = self

        class Logger(dynamic_proxy(ValueCallback)):
            def onReceiveValue(self, arg0):
                ref.log(str(arg0))

        class ReloadRequest(dynamic_proxy(Runnable)):
            def run(self):
                ref._reload_plugin()

        return bool(
            klass.getDeclaredMethod(
                String("inject"),
                String.getClass(),
                ValueCallback.getClass(),
                String.getClass(),
                Boolean.TYPE,
                Runnable.getClass(),
            ).invoke(
                None,
                String(__version__),
                Logger(),
                String(_plugin_path()),
                Boolean(DEBUG_MODE),
                ReloadRequest(),
            )
        )

    def _load(self):
        with self._load_lock:
            self._load_log = []
            stage = "read dex"

            try:
                dex = _read_dex(_plugin_path())

                stage = "load dex"
                self.klass = InMemoryDexClassLoader(
                    ByteBuffer.wrap(dex),
                    ApplicationLoader.applicationContext.getClassLoader(),
                ).loadClass(String(JVM_PLUGIN_CLASS))

                stage = "inject"
                if self._inject(self.klass):
                    self.log("JVM plugin injected successfully")
                else:
                    self.log("JVM plugin declined to inject")
            except EmbeddedAssetError as e:
                self.log(f"Embedded classes.dex is unusable, plugin load aborted: {e}")
                self._show_dialog(
                    "dialog.assets_damaged",
                    self._t("dialog.assets_damaged.message", filename="classes.dex"),
                )
            except BaseException as e:
                self.klass = None
                self._handle_load_failure(stage, e)
            finally:
                self._load_log = None

    def _reload_plugin(self):
        self.log("Reload requested by JVM plugin")

        try:
            self.on_plugin_unload()
        except BaseException as e:
            self.log_exception("Failed during plugin unload before reload", e)

        self.on_plugin_load()

    def on_plugin_load(self):
        threading.Thread(target=self._load, name="tg-streaks-load", daemon=True).start()

    def on_plugin_unload(self):
        klass, self.klass = self.klass, None

        if klass is None:
            return

        try:
            klass.getDeclaredMethod(String("eject")).invoke(None)
            self.log("JVM plugin ejected successfully")
        except Exception as e:
            self.log_exception("Failed to eject JVM plugin", e)


# === EMBEDDED DEX BEGIN ===
# === EMBEDDED DEX END ===
# === EMBEDDED RESOURCES BEGIN ===
# === EMBEDDED RESOURCES END ===
