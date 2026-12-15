"""Prompt format shared by training and evaluation."""
SYS = "המר את הבקשה לקריאות לפעולות של העוזר, שורה לכל פעולה."
BOS, SOT, EOT = 2, 105, 106


def prompt_ids(sp, text):
    return [BOS, SOT] + sp.encode("user\n" + SYS + "\n" + text) + [EOT] + sp.encode("\n") + [SOT] + sp.encode("model\n")


def target_ids(sp, calls):
    return sp.encode("\n".join(calls)) + [EOT]
