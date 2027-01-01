"""Wettervorhersagen fuer das Geraet: nur die Felder, die es anzeigt."""

from __future__ import annotations

import logging
from datetime import timedelta
from typing import Any

from homeassistant.core import HomeAssistant
from homeassistant.util import dt as dt_util

from .const import COMMAND_FORECAST

_LOGGER = logging.getLogger(__name__)

UPDATE_INTERVAL = timedelta(minutes=30)
MAX_ITEMS = 6


def requested_forecasts(layout: dict[str, Any]) -> set[tuple[str, str]]:
    """(entity_id, Art) aller Wetterkarten mit Vorhersage im Layout."""
    return {
        (tile["entity_id"], tile["weather"]["forecast"])
        for tile in layout["tiles"]
        if tile.get("weather", {}).get("forecast")
    }


async def async_forecast_command(hass: HomeAssistant, entity_id: str, kind: str) -> dict[str, Any] | None:
    """Als Befehl verpackt, weil aeltere App-Versionen unbekannte Befehle einfach ignorieren."""
    try:
        response = await hass.services.async_call(
            "weather", "get_forecasts", {"entity_id": entity_id, "type": kind}, blocking=True, return_response=True
        )
    except Exception as err:  # noqa: BLE001
        # Bewusst alles: Timeout oder Netzfehler des Wetterdienstes duerfen nicht bis zum Layout-Abo
        # durchschlagen, sonst zeigt das Geraet statt des Dashboards nur noch einen Fehler.
        _LOGGER.warning("Keine Vorhersage (%s) von %s: %r", kind, entity_id, err)
        return None
    forecast = ((response or {}).get(entity_id) or {}).get("forecast") or []
    return {
        "command": COMMAND_FORECAST,
        "entity_id": entity_id,
        "forecast_type": kind,
        "items": _items(forecast, kind),
    }


def _items(forecast: list[dict[str, Any]], kind: str) -> list[dict[str, Any]]:
    now = dt_util.now()
    items: list[dict[str, Any]] = []
    for entry in forecast:
        when = dt_util.parse_datetime(str(entry.get("datetime")))
        if when is None:
            continue
        when = dt_util.as_local(when)
        if when.date() < now.date() or (kind == "hourly" and when <= now):
            continue
        item: dict[str, Any] = {"date": when.date().isoformat(), "condition": entry.get("condition")}
        if kind == "hourly":
            item["hour"] = when.hour
        if entry.get("is_daytime") is False:
            item["night"] = True  # nur bei "twice_daily"
        if entry.get("temperature") is not None:
            item["temp"] = entry["temperature"]
        if entry.get("templow") is not None:
            item["low"] = entry["templow"]
        items.append(item)
    return items[:MAX_ITEMS]
