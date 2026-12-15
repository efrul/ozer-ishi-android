#!/usr/bin/env python3
"""Builds a MacroDroid macro file (.macro) with one If block per code of macrodroid-tools.json.

Usage: python3 gen_macro.py <macrodroid-tools.json> <out-filled.macro> <out-empty.macro> <table.md>

What the structure rests on (nothing here was imported into MacroDroid):
- wrapper, macro keys, variable object, IfConditionAction, EndIfAction and
  MacroDroidVariableConstraint: field by field from a macro exported in March 2026
  that is published on the web (macroExportVersion 1).
- the action objects in FILLED: class and field names from the open-source
  ruby-macrodroid gem (MIT, October 2020), which describes MacroDroid's export keys.
- the regex condition of the timeout branch: inferred, not seen in an example.
The trigger is left out on purpose: no current example of IntentReceivedTrigger was found,
and a wrong trigger object could stop the import. It is added by hand, once.
"""
import json, random, sys

VAR = "ozer_code"
rnd = random.Random(20261216)          # fixed seed: the same ids on every run


def uid():
    return rnd.randint(-(2 ** 63) + 1, 2 ** 63 - 1)


def variable(local=True):
    return {"dictionary": {"entries": [], "isArray": False, "variableType": 4, "type": "Dictionary"},
            "isActionBlockWorkingVar": False, "isLocalVar": local, "isSecure": False,
            "m_booleanValue": False, "m_decimalValue": 0.0, "m_intValue": 0, "m_name": VAR,
            "m_stringValue": "", "m_type": 2, "supportsInput": True, "supportsOutput": True}


def constraint(value, regex=False):
    return {"checkCase": False, "dictionaryKeys": {"keys": []}, "dictionaryType": 2, "enableRegex": regex,
            "m_booleanValue": False, "m_doubleValue": 0.0, "m_intCompareVariable": False,
            "m_intGreaterThan": False, "m_intLessThan": False, "m_intNotEqual": False, "m_intValue": 0,
            "m_stringComparisonType": 1, "m_stringEqual": True, "m_stringValue": value,
            "m_variable": variable(), "disableLogging": False, "m_SIGUID": uid(),
            "m_classType": "MacroDroidVariableConstraint", "m_constraintList": [],
            "m_isDisabled": False, "m_isOrCondition": False}


def base(cls, **fields):
    a = dict(fields)
    a.update({"disableLogging": False, "m_SIGUID": uid(), "m_classType": cls, "m_constraintList": [],
              "m_isDisabled": False, "m_isOrCondition": False})
    return a


def if_block(value, comment, inner, regex=False):
    head = base("IfConditionAction", dontLogIfConditionIsFalse=True, childrenCollapsed=False, m_comment=comment)
    head["m_constraintList"] = [constraint(value, regex)]
    return [head] + inner + [base("EndIfAction")]


# code -> (MacroDroid action name as in its list, what to choose in it)
ACTIONS = {
    "wifi": "Wifi Configure", "bluetooth": "Bluetooth Configure", "data": "Mobile Data On/Off",
    "airplane": "Airplane Mode On/Off", "hotspot": "HotSpot On/Off", "location": "GPS Enable/Disable",
    "nfc": "NFC Enable/Disable", "saver": "Battery Saver", "dark": "Dark Theme",
    "rotate": "Force Screen Rotation", "sync": "Autosync On/Off", "speaker": "Speakerphone On/Off",
    "awake": "Keep Device Awake", "timeout": "Set Screen Timeout", "font": "Font Scale",
    "notifications": "Clear Notifications", "call": None, "apps": "Kill Background Processes",
}
CHOICE = {"on": "הדלקה", "off": "כיבוי", "big": "גדול", "normal": "רגיל", "clear": "", "kill": "",
          "answer": "", "reject": ""}


def action_name(code):
    key, _, arg = code.partition(" ")
    if key == "call":
        return "Answer Call" if arg == "answer" else "Call Reject"
    return ACTIONS[key]


def filled(code):
    """Action objects after ruby-macrodroid (2020). None = no description found, the branch stays empty."""
    key, _, arg = code.partition(" ")
    st = {"on": 0, "off": 1}.get(arg)
    if key == "wifi":
        return base("SetWifiAction", m_SSID="[Select Wifi]", m_networkId=0, m_state=st)
    if key == "bluetooth":
        return base("SetBluetoothAction", m_deviceAddress="", m_deviceName="", m_state=st)
    if key == "airplane":
        return base("SetAirplaneModeAction", m_state=st)
    if key == "hotspot":
        return base("SetHotspotAction", m_deviceName="", m_state=st, m_turnWifiOn=True,
                    m_useLegacyMechanism=False, m_mechanism=0)
    if key == "awake":
        return base("KeepAwakeAction", m_enabled=(arg == "on"), m_permanent=True, m_screenOption=0,
                    m_secondsToStayAwakeFor=0)
    if code == "call answer":
        return base("AnswerCallAction", m_selectedIndex=0)
    if code == "call reject":
        return base("RejectCallAction")
    return None


def build(codes, fill):
    actions, rows = [], []
    for code in codes:
        key, _, arg = code.partition(" ")
        name = action_name(code)
        is_timeout = key == "timeout"
        choice = "מספר הדקות שאחרי המילה timeout" if is_timeout else CHOICE.get(arg, "")
        act = filled(code) if fill else None
        todo = "לבדוק" if act else "להוסיף"
        comment = "%s: %s%s" % (todo, name, (" (" + choice + ")") if choice else "")
        value = r"^timeout \d+$" if is_timeout else code
        actions += if_block(value, comment, [act] if act else [], regex=is_timeout)
        rows.append((("timeout <דקות>" if is_timeout else code), name, choice, "מולא, לבדוק" if act else "ריק, להוסיף"))
    macro = {
        "breakpoints": [], "disabledTimestamp": 0, "exportedActionBlocks": [],
        "forceEvenIfNotEnabledTimestamp": 0, "isActionBlock": False, "isExtra": False, "isFavourite": False,
        "lastEditedTimestamp": 1797377400000, "localVariables": [variable()],
        "localVarsAlphabetical": True, "m_GUID": uid(), "m_actionList": actions, "m_category": "עוזר",
        "m_constraintList": [],
        "m_description": "מקבל קוד מהעוזר במשתנה %s ומריץ את הפעולה שמתאימה לו. "
                         "להוסיף טריגר Intent Received עם הפעולה il.ozer.assistant.MACRO, "
                         "לבדוק שה-extra בשם name הוא כלים, ולשמור את ה-extra בשם text במשתנה %s." % (VAR, VAR),
        "m_descriptionOpen": True, "m_enabled": True, "m_excludeLog": False, "m_headingColor": 0,
        "m_isOrCondition": False, "m_name": "כלים", "m_triggerList": [],
    }
    return {"globalVariables": [], "macro": macro, "macroExportVersion": 1}, rows


def main():
    cards, out_filled, out_empty, out_table = sys.argv[1:5]
    codes = []
    for t in json.load(open(cards, encoding="utf-8"))["tools"]:
        code = t["run"]["text"]
        codes.append("timeout" if code.startswith("timeout") else code)
    assert len(codes) == len(set(codes)), "duplicate codes"
    for path, fill in ((out_filled, True), (out_empty, False)):
        doc, rows = build(codes, fill)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(doc, f, ensure_ascii=False, separators=(",", ":"))
        if fill:
            with open(out_table, "w", encoding="utf-8") as f:
                f.write("| הקוד (התנאי בענף) | הפעולה ב-MacroDroid | מה לבחור בה | בקובץ |\n|---|---|---|---|\n")
                for code, name, choice, state in rows:
                    f.write("| `%s` | %s | %s | %s |\n" % (code, name, choice or " ", state))
        n_if = sum(1 for a in doc["macro"]["m_actionList"] if a["m_classType"] == "IfConditionAction")
        n_act = len(doc["macro"]["m_actionList"]) - 2 * n_if
        print(path, "branches:", n_if, "filled actions:", n_act)


if __name__ == "__main__":
    main()
