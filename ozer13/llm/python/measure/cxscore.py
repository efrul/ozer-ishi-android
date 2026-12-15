"""The 30 complex requests (15 scored: 11 with two or three requests, 4 single) through the combined app, per configuration.
Hand verdicts from probe4/cx_{base,nonlu,gemma,gemma_nonlu}.jsonl (15.12 ~17:30): R right, P only part of it (the first
request), A the right things are one tap away, W wrong (wrong message text, light turned off, nothing added).
The model is asked on only 3 of the 30 (CX0010, CX0013, CX0024): the rules take the rest first."""
V = {"CX0001": "P", "CX0002": "P", "CX0003": "P", "CX0004": "P", "CX0005": "W", "CX0006": "P", "CX0007": "W",
     "CX0008": "W", "CX0009": "P", "CX0010": "A", "CX0011": "R", "CX0026": "R", "CX0027": "R", "CX0028": "R", "CX0030": "R"}
import collections
c = collections.Counter(V.values())
print("same in all four configurations (no classifier / classifier / + Gemma / Gemma instead of the classifier):", dict(c))
print("Gemma v2 alone, asked directly (runs/eval_r2lite.json): multi 8/11, single 1/4")
