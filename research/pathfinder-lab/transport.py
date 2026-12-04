"""Load the planner version's unchanged, independently pinned stdin adapter."""
import importlib.util


class ContractError(ValueError):
    pass


def candidate(jar, adapter_path, catalog, java, timeout):
    spec = importlib.util.spec_from_file_location('pinned_planner_adapter',adapter_path)
    adapter = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(adapter)

    def ask(frame,goal):
        try:
            return adapter.plan(jar,frame,goal,catalog,java=java,timeout=timeout)
        except adapter.ContractError as exc:
            raise ContractError(str(exc)) from exc
    return ask
