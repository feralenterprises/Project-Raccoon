"""Bind the unchanged interface codec to the reviewed PF-E02 action model."""
import importlib.util
from pathlib import Path

ACTION_MODEL = '2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c'

spec = importlib.util.spec_from_file_location(
    'e02_interface_codec', Path(__file__).with_name('interface_adapter.py'))
codec = importlib.util.module_from_spec(spec)
spec.loader.exec_module(codec)
codec.ACTION_MODEL = ACTION_MODEL
ContractError = codec.ContractError
plan = codec.plan
