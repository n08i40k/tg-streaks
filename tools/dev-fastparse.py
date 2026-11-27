import json
import re
import time
import traceback

from android.util import Log
from base_plugin import BasePlugin

__id__ = "dev-fastparse"
__name__ = "Dev Fastparse"
__description__ = "Заменяет квадратичный разбор входящего буфера в dev-сервере exteraGram на инкрементальный и убирает повторную загрузку плагина при заливке"
__author__ = "@n08i40k_extera"
__version__ = "1.1.0"
__icon__ = "tiktok_streak/4"
__min_version__ = "12.1.1"

TAG = "dev-fastparse"

# recv chunk the dev server reads with; the stock value makes multi-megabyte
# uploads take thousands of round trips through the parser
BUFFER_SIZE = 1 << 18

_TOKENS = re.compile(rb'[{}"\\]')

# write_plugin loads the plugin by itself, and dev clients (extera dev-sync,
# tools/device.mjs) follow it with reload_plugin, which would load it a second
# time; a reload this soon after a write is dropped
RELOAD_AFTER_WRITE_WINDOW = 30.0

# fileno -> [depth, in_string, scanned, obj_start, skip]
_states = {}

# attribute name -> the DevServer class attribute replaced by this plugin
_originals = {}


def _log(message):
    Log.i(TAG, str(message))


def _process_buffer(cls, buffer, client_socket):
    try:
        key = client_socket.fileno()
    except Exception:
        key = None

    state = _states.get(key)
    if state is None or state[2] > len(buffer):
        state = [0, False, 0, 0, 0]

    depth, in_string, scanned, obj_start, skip = state
    consumed = 0

    for match in _TOKENS.finditer(buffer, scanned):
        index = match.start()
        if index < skip:
            continue

        token = buffer[index]

        if in_string:
            if token == 0x5C:  # backslash
                skip = index + 2
            elif token == 0x22:  # quote
                in_string = False
        elif token == 0x22:
            in_string = True
        elif token == 0x7B:  # {
            if depth == 0:
                obj_start = index
            depth += 1
        elif token == 0x7D:  # }
            depth -= 1
            if depth <= 0:
                depth = 0
                chunk = bytes(buffer[obj_start : index + 1])
                consumed = index + 1
                try:
                    command = json.loads(chunk.decode("utf-8"))
                except Exception as e:
                    _log(f"dropping malformed command: {e}")
                else:
                    cls._process_command(command, client_socket)

    if consumed:
        rest = buffer[consumed:]
        obj_start = max(0, obj_start - consumed)
        skip = max(0, skip - consumed)
    else:
        rest = buffer

    if key is not None:
        if rest:
            _states[key] = [depth, in_string, len(rest), obj_start, skip]
        else:
            _states.pop(key, None)

    return rest


def _call_original(cls, name, *args, **kwargs):
    return _originals[name].__get__(None, cls)(*args, **kwargs)


def _written_at(cls):
    # kept on the class so that a write of this very plugin is still known
    # to the instance loaded by that write
    written = cls.__dict__.get("_dev_fastparse_written")
    if written is None:
        written = {}
        cls._dev_fastparse_written = written
    return written


def _handle_write_plugin(cls, command, *args, **kwargs):
    plugin_id = command.get("plugin_id") if isinstance(command, dict) else None
    if plugin_id:
        _written_at(cls)[plugin_id] = time.monotonic()
    return _call_original(cls, "_handle_write_plugin", command, *args, **kwargs)


def _reload_plugin(cls, plugin_id, *args, **kwargs):
    written_at = _written_at(cls).pop(plugin_id, None)
    if written_at is not None:
        elapsed = time.monotonic() - written_at
        if elapsed < RELOAD_AFTER_WRITE_WINDOW:
            _log(
                f"skipping reload of '{plugin_id}': loaded by write_plugin {elapsed:.1f}s ago"
            )
            return None
    return _call_original(cls, "_reload_plugin", plugin_id, *args, **kwargs)


_PATCHES = {
    "_process_buffer": _process_buffer,
    "_handle_write_plugin": _handle_write_plugin,
    "_reload_plugin": _reload_plugin,
}

for _patch in _PATCHES.values():
    _patch._dev_fastparse = True


class DevFastparsePlugin(BasePlugin):
    def on_plugin_load(self):
        try:
            import dev_server

            cls = dev_server.DevServer

            for name, patch in _PATCHES.items():
                current = cls.__dict__[name]
                if getattr(
                    getattr(current, "__func__", current), "_dev_fastparse", False
                ):
                    _log(f"{name} is already patched")
                    continue

                _originals[name] = current
                setattr(cls, name, classmethod(patch))

            self._original_buffer_size = cls.BUFFER_SIZE
            cls.BUFFER_SIZE = BUFFER_SIZE

            _log(
                f"patched {', '.join(_originals) or 'nothing'}: "
                f"BUFFER_SIZE {self._original_buffer_size} -> {cls.BUFFER_SIZE}, "
                f"SOCKET_TIMEOUT={cls.SOCKET_TIMEOUT}"
            )
        except BaseException:
            _log("patch failed:\n" + traceback.format_exc())

    def on_plugin_unload(self):
        try:
            import dev_server

            cls = dev_server.DevServer

            for name, original in _originals.items():
                setattr(cls, name, original)
            _originals.clear()
            _states.clear()

            original_buffer_size = getattr(self, "_original_buffer_size", None)
            if original_buffer_size is not None:
                cls.BUFFER_SIZE = original_buffer_size

            _log("restored the original dev server")
        except BaseException:
            _log("restore failed:\n" + traceback.format_exc())
