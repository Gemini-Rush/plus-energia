"""Los tests nunca dependen del .env de quien los corre: fijamos decisor por reglas, sin LLM y umbral fijo.

Se asigna (no setdefault) porque load_dotenv no pisa variables ya definidas.
"""
import os

os.environ["DECIDER"] = "reglas"
os.environ["LLM_PROVIDER"] = "offline"
os.environ["UMBRAL"] = "0.85"
os.environ["OFFLINE"] = "0"
os.environ["VISION_PROVIDER"] = ""
os.environ["VISION_MODEL_RESPALDO"] = ""
os.environ["GOOGLE_API_KEY_RESPALDO"] = ""
os.environ["VISION_TIMEOUT_INTENTO"] = "6"
os.environ["VISION_LIMITE_TOTAL"] = "24"
