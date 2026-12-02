import sqlite3, sys
con = sqlite3.connect(sys.argv[1]); cur = con.cursor()
cur.execute("select listId,id,done,reminderEnabled,reminderRepeat,reminderTimeMinutes,reminderNextTriggerAt,title from todos where listId=29 order by id")
for r in cur.fetchall():
    t = r[7]
    try: title = bytes(t).decode("utf-8") if isinstance(t,(bytes,bytearray)) else str(t)
    except Exception: title = repr(t)
    print(r[:7], title)
con.close()