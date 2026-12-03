"""Plazo, textos de franjas, validación de teléfono y zona, y persistencia de sesiones."""
from datetime import date, datetime

from app import franjas as fr
from app.sesiones import Sesion, Sesiones


def dt(y, m, d, h=10):
    return datetime(y, m, d, h, 0)


# ------------------------------------------------------------------ plazo
def test_antes_de_las_17_se_ofrece_desde_manana():
    assert fr.primer_dia_ofrecible(dt(2026, 12, 1, 10)) == date(2026, 12, 2)     # martes 10:00 → miércoles


def test_despues_de_las_17_se_salta_manana():
    assert fr.primer_dia_ofrecible(dt(2026, 12, 1, 17)) == date(2026, 12, 3)     # martes 17:00 → jueves


def test_fin_de_semana_empieza_el_lunes():
    assert fr.primer_dia_ofrecible(dt(2026, 12, 5, 10)) == date(2026, 12, 7)     # sábado → lunes
    assert fr.primer_dia_ofrecible(dt(2026, 12, 4, 18)) == date(2026, 12, 8)     # viernes 18:00 → martes


def test_plazo_son_tres_dias_habiles_y_dias_calendario_para_el_backend():
    desde, dias_calendario, habiles = fr.ventana_de_plazo(dt(2026, 12, 3, 10))   # jueves 10:00
    assert desde == date(2026, 12, 4)
    assert habiles == [date(2026, 12, 4), date(2026, 12, 7), date(2026, 12, 8)]  # viernes, lunes, martes
    assert dias_calendario == 7                                                  # se piden 7 días al backend


# ------------------------------------------------------------------ textos
def test_texto_de_boton_y_de_mensaje():
    assert fr.franja_corta(date(2026, 12, 3), 9, 11) == "jue 3 dic · 9–11 a. m."
    assert fr.franja_corta(date(2026, 12, 3), 14, 16) == "jue 3 dic · 2–4 p. m."
    assert fr.franja_larga(date(2026, 12, 3), 9, 11) == "jueves 3 de diciembre, de 9–11 a. m."
    assert fr.ventana_txt(11, 13) == "11 a. m. a 1 p. m."


def test_botones_tienen_hasta_cuatro_franjas_y_otro_dia():
    slots = [{"visitDate": "2026-12-03", "windowStart": f"{i:02d}:00:00", "windowEnd": f"{i + 2:02d}:00:00"}
             for i in (9, 11, 14, 16, 9)]
    botones = fr.botones_de_slots(slots)
    assert len(botones) == 5
    assert botones[0]["id"] == "fr:2026-12-03_09-11"
    assert botones[-1] == {"id": "menu:otro_dia", "label": "Otro día"}


def test_clave_de_franja_ida_y_vuelta():
    assert fr.parsear(fr.clave(date(2026, 12, 3), 14, 16)) == (date(2026, 12, 3), 14, 16)


# ------------------------------------------------------------------ teléfono y zona
def test_telefono_valido_acepta_formatos_peruanos():
    assert fr.telefono_valido("987 123 456") == "987123456"
    assert fr.telefono_valido("+51 987123456") == "987123456"
    assert fr.telefono_valido("51987123456") == "987123456"


def test_telefono_invalido():
    for malo in ["123456789", "98712345", "9871234567", "", None, "+1 987123456", "abc"]:
        assert fr.telefono_valido(malo) is None, malo


def test_zona_desde_distrito_sin_tildes():
    assert fr.zona_de("Comas") == "PANAMERICANA"
    assert fr.zona_de("Breña") == "COLONIAL"
    assert fr.zona_de("brena") == "COLONIAL"
    assert fr.zona_de("Huacho") == "NORTE_CHICO"
    assert fr.zona_de("Miraflores") is None


# ------------------------------------------------------------------ sesiones (SQLite)
def test_sesion_se_guarda_y_se_recupera(tmp_path):
    ruta = tmp_path / "sesiones.db"
    store = Sesiones(str(ruta))
    s = Sesion(telefono="987000001", nombre="Ana Prueba", distrito="Comas", zona="PANAMERICANA",
               calle="Av. Ficticia 100", esperando="franja",
               ofrecidas=[{"visitDate": "2026-12-03", "windowStart": "09:00:00", "windowEnd": "11:00:00"}])
    store.guardar(s)
    store.agregar(s, "cliente", "hola")
    store.agregar(s, "asistente", "¿Tu casa está en este punto?", [{"id": "dir:ok", "label": "Sí, es ahí"}])

    otra = Sesiones(str(ruta)).obtener("987000001")          # otra conexión, mismo archivo
    assert otra.nombre == "Ana Prueba" and otra.esperando == "franja"
    assert otra.ofrecidas[0]["windowStart"] == "09:00:00"
    assert [m["de"] for m in otra.historial] == ["cliente", "asistente"]
    assert otra.sin_respuesta()


def test_sin_respuesta_solo_si_el_ultimo_fue_del_asistente_o_pluz(tmp_path):
    store = Sesiones(str(tmp_path / "y.db"))
    s = Sesion(telefono="987000002")
    store.guardar(s)
    assert not s.sin_respuesta()
    store.agregar(s, "asistente", "hola")
    assert s.sin_respuesta()
    store.agregar(s, "cliente", "ya")
    assert not s.sin_respuesta()


def test_borrar_todas_las_sesiones(tmp_path):
    store = Sesiones(str(tmp_path / "x.db"))
    store.guardar(Sesion(telefono="987000003"))
    store.borrar_todas()
    assert store.todas() == [] and store.obtener("987000003") is None
