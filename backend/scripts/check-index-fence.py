"""Exercise real index statements after the isolated vector suite has stopped its Web process."""
import os
from pathlib import Path
import subprocess
import time
from uuid import UUID, uuid4

DB = 'auth_test_vector_ai002a'
PSQL = ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', DB]
SQL = Path(__file__).resolve().parents[1] / 'src/main/resources/sql/knowledge-index'


def sql(query):
    return subprocess.run(PSQL, input=query, text=True, capture_output=True,
                          timeout=6, check=True).stdout.strip()


def check(operation):
    key = UUID(sql("SELECT id FROM knowledge_index WHERE status='READY' ORDER BY id LIMIT 1"))
    lease = uuid4()
    # Candidate has all its chunks. Only expiry should prevent publishing it.
    statement = (SQL / (operation + '.sql')).read_text().replace(':id', f"'{key}'").replace(':lease', f"'{lease}'")
    statement = statement.replace(':reason', "'INDEXING_FAILED'").replace(':retry', 'false')
    sql(f"""UPDATE knowledge_index SET status='INDEXING', lease_id='{lease}',
           lease_until=clock_timestamp()+interval '1 second' WHERE id='{key}';""")
    with subprocess.Popen(PSQL, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL, text=True) as lock:
        lock.stdin.write(f"BEGIN; SELECT pg_backend_pid() FROM knowledge_index WHERE id='{key}' FOR UPDATE;\n")
        lock.stdin.flush()
        pid = int(lock.stdout.readline())
        with subprocess.Popen(PSQL, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL, text=True) as waiter:
            try:
                waiter.stdin.write("SET statement_timeout='5s'; BEGIN; " + statement + " RETURNING 1; ROLLBACK;\n")
                waiter.stdin.close()
                deadline = time.monotonic() + 3
                while True:
                    state = sql(f"""SELECT lease_until>clock_timestamp(), EXISTS (
                        SELECT FROM pg_stat_activity WHERE {pid}=ANY(pg_blocking_pids(pid)))
                        FROM knowledge_index WHERE id='{key}'""")
                    if state == 't|t':
                        break
                    if state.startswith('f') or time.monotonic() >= deadline:
                        raise RuntimeError('Waiter did not reach the locked row before expiry')
                while sql(f"SELECT lease_until>clock_timestamp() FROM knowledge_index WHERE id='{key}'") == 't':
                    if time.monotonic() >= deadline:
                        raise TimeoutError('Expected lease expiry')
                    time.sleep(.025)
            finally:
                lock.communicate("ROLLBACK;\n", timeout=5)
            assert waiter.wait(6) == 0
            assert not waiter.stdout.read().strip(), f'{operation} accepted an expired lease'
    sql(f"UPDATE knowledge_index SET status='READY',lease_until=NULL,lease_id=NULL WHERE id='{key}';")


if __name__ == '__main__':
    if not __debug__ or os.getenv('PGHOST') != '127.0.0.1' or os.getenv('PGUSER') != 'engtest' or not os.getenv('PGPORT'):
        raise RuntimeError('Use only the disposable check-core cluster')
    for action in ('renew', 'ready', 'fail'):
        check(action)
    print('INDEX_FENCE_PASS')
