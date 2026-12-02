import sqlite3, sys
db = sys.argv[1]
con = sqlite3.connect(db)
cur = con.cursor()
cur.execute("select count(*) from todos"); print("todos_total", cur.fetchone()[0])
cur.execute("select listId, count(*) from todos group by listId order by listId"); print("by_list", cur.fetchall())
cur.execute("select name, value from meta"); print("meta", cur.fetchall())
cur.execute("select listId,id,done,reminderEnabled,reminderRepeat,reminderTimeMinutes,reminderNextTriggerAt from todos where listId=29 and id in (1,3,4,5,6,7,8,900,901) order by id")
for r in cur.fetchall(): print("ROW", r)
cur.execute("select * from room_master_table"); print("room_master", cur.fetchall())
con.close()
