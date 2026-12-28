# -*- coding: utf-8 -*-
import sqlite3
import sys
import json
import os

p = sys.argv[1]
c = sqlite3.connect(p)
print("db:", p)
print("tables:", [r[0] for r in c.execute("select name from sqlite_master where type='table'")])
for t in ["focus_session", "pet_state", "chat_message", "memory"]:
    try:
        n = c.execute("select count(*) from " + t).fetchone()[0]
        print(t, "rows=", n)
        for row in c.execute("select * from " + t + " limit 8"):
            print("   ", row)
    except Exception as e:
        print(t, "ERR", e)
