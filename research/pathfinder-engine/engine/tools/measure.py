"""Peak child RSS for a single measured Linux subprocess."""
import resource
import subprocess
import sys
import time

if not sys.platform.startswith('linux'):
    raise SystemExit('peak RSS reporting expects Linux KiB semantics')
start = time.perf_counter()
subprocess.run(sys.argv[1:], check=True)
print(f'process_peak_rss_kib={resource.getrusage(resource.RUSAGE_CHILDREN).ru_maxrss} '
      f'elapsed_s={time.perf_counter()-start:.3f}', file=sys.stderr)
