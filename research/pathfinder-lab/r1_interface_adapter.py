"""Pin the frozen v1 interface codec to the PF-E02-R1 action model."""
import importlib.util
from pathlib import Path

ACTION_MODEL = 'd1e43ab340b23c077192f8f61ab0e5efc2678d9a0879e624b2bc330cae1f50f1'
spec = importlib.util.spec_from_file_location(
    'r1_interface_codec', Path(__file__).with_name('interface_adapter.py'))
codec = importlib.util.module_from_spec(spec)
spec.loader.exec_module(codec)
codec.ACTION_MODEL = ACTION_MODEL
ContractError = codec.ContractError
plan = codec.plan
