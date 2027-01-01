"""Uebersetzt ein Lovelace-Dashboard in eine schlichte Beschreibung fuer das E-Ink-Geraet.

Das Geraet bekommt: {"columns": n, "tiles": [{"entity_id", "name"?, "action"?}], "error"?}
action = {"domain", "service", "data"} oder fehlt (reine Anzeige).

Bei Ansichten mit Sections kommt die Anordnung dazu (aeltere App-Versionen ignorieren sie):
  "sections": [{"rows": [{"heading": text} | {"cells": [{"tile": index, "w": 1-12, "x"?, "rows"?}], "list"?}]}]
und die Kacheln haben zusaetzlich "icon"?, "hide_state"?, "precision"? und
  "weather"? ({"current", "forecast"?, "slots"?}).
  "x" (Spalte 0-12) steht nur da, wo links davon eine Luecke ist.
"""

from __future__ import annotations

import logging
from typing import Any

from homeassistant.config_entries import ConfigEntry
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import HomeAssistantError
from homeassistant.helpers import entity_registry as er

from .const import CONF_DASHBOARD

_LOGGER = logging.getLogger(__name__)

# Mehr passen nicht auf eine Seite, das Geraet blaettert dann (z.B. 8 Kacheln je Seite).
MAX_TILES = 48
DEFAULT_COLUMNS = 2
MAX_COLUMNS = 4

# Ohne tap_action: diese Domains werden beim Tippen umgeschaltet ...
TOGGLE_DOMAINS = {
    "automation", "cover", "fan", "group", "humidifier", "input_boolean", "light",
    "media_player", "siren", "switch", "valve",
}
# ... und diese ausgeloest.
TRIGGER_SERVICES = {
    "button": "press",
    "input_button": "press",
    "scene": "turn_on",
    "script": "turn_on",
}
STACK_CARDS = {"grid", "vertical-stack", "horizontal-stack"}


async def async_build_layout(hass: HomeAssistant, entry: ConfigEntry) -> dict[str, Any]:
    url_path = entry.options.get(CONF_DASHBOARD)
    if not url_path:
        return _error("no_dashboard")

    dashboard = _get_dashboard(hass, url_path)
    if dashboard is None:
        return _error("dashboard_not_found")
    try:
        config = await dashboard.async_load(False)
    except HomeAssistantError as err:
        _LOGGER.warning("Dashboard %s nicht ladbar: %s", url_path, err)
        return _error("dashboard_not_found")

    views = config.get("views") if isinstance(config, dict) else None
    if not views:
        # Automatisch erzeugte Dashboards ("strategy") haben keine festen Karten.
        return _error("unsupported_dashboard")

    view = views[0]
    if view.get("sections"):
        return _build_sections(hass, view)

    cards = list(view.get("cards") or [])
    tiles: list[dict[str, Any]] = []
    for card in cards:
        _collect(card, tiles)

    if not tiles:
        return _error("no_tiles")
    if len(tiles) > MAX_TILES:
        _LOGGER.info("Dashboard %s hat %d Kacheln, zeige nur %d", url_path, len(tiles), MAX_TILES)

    return {
        "columns": _columns(cards),
        "tiles": tiles[:MAX_TILES],
    }


def _columns(cards: list[Any]) -> int:
    """Spalten fuer das einfache Raster: die einer einzelnen grid-Karte, sonst der Standard."""
    columns: Any = None
    if len(cards) == 1 and isinstance(cards[0], dict) and cards[0].get("type") == "grid":
        columns = _number(cards[0].get("columns"))
    return max(1, min(int(columns or DEFAULT_COLUMNS), MAX_COLUMNS))


# Raster einer Section wie in HA: 12 Spalten, Standardbreite je Kartentyp, alles andere volle Breite.
GRID_COLUMNS = 12
DEFAULT_WIDTH = {"button": 6, "entity": 6, "sensor": 6, "tile": 6}
# Ab hier (drei und mehr nebeneinander) zeigt das Geraet reine Messwerte ohne Standard-Icon.
COMPACT_WIDTH = 4.5
DEFAULT_FORECAST_SLOTS = 3
MAX_FORECAST_SLOTS = 6

DOMAIN_ICONS = {
    "automation": "robot", "binary_sensor": "checkbox-blank-circle-outline", "button": "gesture-tap-button",
    "climate": "thermostat", "cover": "window-shutter", "fan": "fan", "humidifier": "air-humidifier",
    "input_boolean": "toggle-switch-outline", "input_button": "gesture-tap-button", "light": "lightbulb",
    "lock": "lock", "media_player": "speaker", "person": "account", "scene": "palette",
    "script": "script-text", "siren": "bullhorn", "sun": "white-balance-sunny", "switch": "power",
    "vacuum": "robot-vacuum", "valve": "pipe-valve",
}
DEVICE_CLASS_ICONS = {
    "battery": "battery", "carbon_dioxide": "molecule-co2", "door": "door", "energy": "lightning-bolt",
    "humidity": "water-percent", "illuminance": "brightness-5", "motion": "motion-sensor", "outlet": "power-plug",
    "power": "flash", "pressure": "gauge", "temperature": "thermometer", "window": "window-closed-variant",
}


class _Flow:
    """Ordnet Karten wie das HA-Raster: nebeneinander, solange die Spalten reichen, sonst neue Zeile.

    Schmale Stapel sind Bloecke aus mehreren Zeilen und stehen mit ihren Nachbarn in einem Band.
    """

    def __init__(self, columns: float = GRID_COLUMNS) -> None:
        self.rows: list[dict[str, Any]] = []
        self._columns = columns
        # Aktuelles Band: je Zeile die Zellen mit ihrer Startspalte
        self._band: list[list[tuple[float, dict[str, Any]]]] = []
        self._headings: list[dict[str, Any]] = []
        self._lists: list[dict[str, Any]] = []
        self._used = 0.0

    def cell(self, cell: dict[str, Any]) -> None:
        self.block(cell["w"], [{"cells": [cell]}])

    def block(self, width: float, rows: list[dict[str, Any]]) -> None:
        if self._used + width > self._columns + 0.05:
            self.flush()
        level = 0
        for index, row in enumerate(rows):
            # Ueberschriften und Listen brauchen die ganze Breite: vor bzw. hinter das Band.
            if "heading" in row:
                before_list = index + 1 < len(rows) and rows[index + 1].get("list")
                (self._lists if before_list else self._headings).append(row)
            elif row.get("list"):
                self._lists.append(row)
            else:
                if level == len(self._band):
                    self._band.append([])
                x = 0.0
                for cell in row["cells"]:
                    x = cell.get("x", x)
                    self._band[level].append((self._used + x, cell))
                    x += cell["w"]
                level += 1
        self._used += width

    def row(self, row: dict[str, Any]) -> None:
        self.flush()
        self.rows.append(row)

    def flush(self) -> None:
        self.rows.extend(self._headings)
        for band_row in self._band:
            cells: list[dict[str, Any]] = []
            end = 0.0
            for x, cell in band_row:
                cell.pop("x", None)
                if x - end > 0.05:
                    cell["x"] = round(x, 2)
                cells.append(cell)
                end = x + cell["w"]
            self.rows.append({"cells": cells})
        self.rows.extend(self._lists)
        self._band = []
        self._headings = []
        self._lists = []
        self._used = 0.0


def _build_sections(hass: HomeAssistant, view: dict[str, Any]) -> dict[str, Any]:
    tiles: list[dict[str, Any]] = []
    sections: list[dict[str, Any]] = []
    blocks = [view.get("cards"), *(section.get("cards") for section in view["sections"])]
    for cards in blocks:
        flow = _Flow()
        before = len(tiles)
        for card in cards or []:
            _place(hass, card, flow, tiles, None)
        flow.flush()
        # Nur eine Ueberschrift (frisch angelegte Section) ist noch kein Inhalt.
        if len(tiles) > before:
            sections.append({"rows": flow.rows})
    if not tiles:
        return _error("no_tiles")
    # columns ist nur noch fuer App-Versionen vor 0.4.0, die "sections" nicht kennen.
    columns = _columns([card for cards in blocks for card in cards or []])
    return {"columns": columns, "tiles": tiles, "sections": sections}


def _place(
    hass: HomeAssistant, card: Any, flow: _Flow, tiles: list[dict[str, Any]], width: float | None
) -> None:
    """width: vom umgebenden Stapel vorgegebene Breite, sonst gilt die der Karte."""
    if not isinstance(card, dict):
        return
    card_type = card.get("type")
    if width is None:
        width = _width(card)

    if card_type == "heading":
        if heading := _text(card.get("heading")):
            flow.row({"heading": heading})
        return

    title = _text(card.get("title"))
    if card_type in STACK_CARDS:
        children = card.get("cards") or []
        full = width >= GRID_COLUMNS
        if full:
            flow.flush()
        block_width = width
        target = flow if full else _Flow(block_width)
        if title:
            target.row({"heading": title})
        if card_type == "horizontal-stack":
            width = width / max(1, len(children))
        elif card_type == "grid":
            width = width / max(1, _number(card.get("columns")) or 3)
        for child in children:
            _place(hass, child, target, tiles, width)
        target.flush()
        if not full and target.rows:
            flow.block(block_width, target.rows)
    elif card_type == "entities":
        if title:
            flow.row({"heading": title})
        for row in card.get("entities") or []:
            row = {"entity": row} if isinstance(row, str) else row
            if isinstance(row, dict) and row.get("entity") and len(tiles) < MAX_TILES:
                tiles.append(_styled_tile(hass, row, GRID_COLUMNS))
                flow.row({"cells": [{"tile": len(tiles) - 1, "w": GRID_COLUMNS}], "list": True})
    elif card.get("entity"):
        if len(tiles) >= MAX_TILES:
            _LOGGER.info("Mehr als %d Kacheln, zeige den Rest nicht", MAX_TILES)
            return
        tiles.append(_styled_tile(hass, card, width))
        cell: dict[str, Any] = {"tile": len(tiles) - 1, "w": round(width, 2)}
        if rows := _number((card.get("grid_options") or {}).get("rows")):
            cell["rows"] = rows
        flow.cell(cell)


def _width(card: dict[str, Any]) -> float:
    columns = (card.get("grid_options") or {}).get("columns")
    if columns is None:
        # Altes Format mit 4 statt 12 Spalten
        columns = (card.get("layout_options") or {}).get("grid_columns")
        if number := _number(columns):
            columns = number * 3
    if columns is None:
        return DEFAULT_WIDTH.get(card.get("type"), GRID_COLUMNS)
    number = _number(columns)
    return max(1, min(number, GRID_COLUMNS)) if number else GRID_COLUMNS  # "full"


def _styled_tile(hass: HomeAssistant, card: dict[str, Any], width: float) -> dict[str, Any]:
    tile = _tile(card)
    if not _text(tile.get("name")):
        tile.pop("name", None)
    entity_id = card["entity"]
    domain = entity_id.split(".", 1)[0]

    if domain == "weather":
        is_card = card.get("type") == "weather-forecast"
        weather: dict[str, Any] = {"current": not is_card or card.get("show_current") is not False}
        if is_card and card.get("show_forecast") is not False:
            weather["forecast"] = card.get("forecast_type") or "daily"
            slots = _number(card.get("forecast_slots")) or DEFAULT_FORECAST_SLOTS
            weather["slots"] = int(max(1, min(slots, MAX_FORECAST_SLOTS)))
        tile["weather"] = weather
        return tile

    # Skripte, Szenen und Taster haben keinen sinnvollen Zustand; button zeigt ihn nur auf Wunsch.
    if (
        domain in TRIGGER_SERVICES
        or card.get("hide_state")
        or (card.get("type") == "button" and not card.get("show_state"))
    ):
        tile["hide_state"] = True

    if (precision := _precision(hass, entity_id)) is not None:
        tile["precision"] = precision

    icon = _text(card.get("icon"))
    if icon is None and ("action" in tile or width > COMPACT_WIDTH):
        icon = _default_icon(hass, entity_id, domain)
    if icon and icon.startswith("mdi:") and card.get("show_icon") is not False:
        tile["icon"] = icon[4:]
    return tile


def _precision(hass: HomeAssistant, entity_id: str) -> int | None:
    """Nachkommastellen wie in HA: vom Nutzer eingestellt, sonst die Empfehlung der Integration."""
    entry = er.async_get(hass).async_get(entity_id)
    options = entry.options.get("sensor", {}) if entry else {}
    precision = options.get("display_precision")
    return options.get("suggested_display_precision") if precision is None else precision


def _default_icon(hass: HomeAssistant, entity_id: str, domain: str) -> str | None:
    state = hass.states.get(entity_id)
    attributes = state.attributes if state else {}
    if icon := _text(attributes.get("icon")):
        return icon
    name = DEVICE_CLASS_ICONS.get(attributes.get("device_class")) or DOMAIN_ICONS.get(domain)
    return f"mdi:{name}" if name else None


def _text(value: Any) -> str | None:
    """Nur echte Texte: keine JavaScript-Vorlagen von custom:button-card, keine leeren Namen."""
    if not isinstance(value, str) or not value.strip() or value.lstrip().startswith("[[["):
        return None
    return value.strip()


def _number(value: Any) -> float | None:
    if isinstance(value, bool) or not isinstance(value, (int, float)) or value <= 0:
        return None
    return value


def _collect(card: dict[str, Any], tiles: list[dict[str, Any]]) -> None:
    card_type = card.get("type")
    if card_type in STACK_CARDS:
        for child in card.get("cards") or []:
            _collect(child, tiles)
    elif card_type == "entities":
        for row in card.get("entities") or []:
            row = {"entity": row} if isinstance(row, str) else row
            if isinstance(row, dict) and row.get("entity"):
                tiles.append(_tile(row))
    elif card.get("entity"):
        tiles.append(_tile(card))


def _tile(card: dict[str, Any]) -> dict[str, Any]:
    entity_id = card["entity"]
    tile: dict[str, Any] = {"entity_id": entity_id}
    if isinstance(card.get("name"), str):
        tile["name"] = card["name"]
    action = _action(entity_id, card.get("tap_action"))
    if action:
        tile["action"] = action
    return tile


def _action(entity_id: str, tap_action: Any) -> dict[str, Any] | None:
    domain = entity_id.split(".", 1)[0]
    kind = tap_action.get("action") if isinstance(tap_action, dict) else None

    if kind in (None, "more-info", "toggle"):
        # Ein Infodialog geht auf dem E-Reader nicht, also wie "toggle" behandeln.
        if domain in TOGGLE_DOMAINS:
            return {"domain": domain, "service": "toggle", "data": {"entity_id": entity_id}}
        if domain in TRIGGER_SERVICES:
            return {"domain": domain, "service": TRIGGER_SERVICES[domain], "data": {"entity_id": entity_id}}
        return None

    if kind in ("perform-action", "call-service"):
        full = tap_action.get("perform_action") or tap_action.get("service") or ""
        if "." not in full:
            return None
        action_domain, service = full.split(".", 1)
        data = dict(tap_action.get("data") or tap_action.get("service_data") or {})
        data.update(tap_action.get("target") or {})
        return {"domain": action_domain, "service": service, "data": data}

    # navigate, url, assist, ...: auf dem E-Reader nicht sinnvoll -> reine Anzeige
    return None


def _get_dashboard(hass: HomeAssistant, url_path: str) -> Any:
    """Die Lovelace-Interna aendern sich zwischen HA-Versionen, daher defensiv."""
    data = hass.data.get("lovelace")
    dashboards = getattr(data, "dashboards", None)
    if dashboards is None and isinstance(data, dict):
        dashboards = data.get("dashboards")
    return (dashboards or {}).get(url_path)


def _error(code: str) -> dict[str, Any]:
    return {"columns": DEFAULT_COLUMNS, "tiles": [], "error": code}
