"""The 30 complex requests on the rule-fixes version (503915c), per configuration. 15 scored, as in cxscore.py.
Rows whose reply changed from the 218764e run were judged again by hand from probe6/cx_*.jsonl (the rule fixes split
requests with two or three parts). The model is not asked on any scored row here: all four configurations are the same.
CX0010: Waze opens; music needs one-time notification access on a fresh phone - counted right."""
import collections
V = {"CX0001": "R", "CX0002": "P", "CX0003": "R", "CX0004": "R", "CX0005": "R", "CX0006": "P", "CX0007": "W",
     "CX0008": "R", "CX0009": "R", "CX0010": "R", "CX0011": "R", "CX0026": "R", "CX0027": "R", "CX0028": "R", "CX0030": "R"}
print("same in all four configurations:", dict(collections.Counter(V.values())), "(218764e: R 5, P 6, A 1, W 3)")
