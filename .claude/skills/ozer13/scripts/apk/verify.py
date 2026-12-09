import sys, hashlib
sys.path.insert(0, sys.argv[1])
import apksigtool as t
for apk in sys.argv[2:]:
    name = apk.rsplit('/', 1)[-1]
    _, blk = t.extract_v2_sig(apk)
    for pair in t.parse_apk_signing_block(blk).pairs:
        b = pair.value
        if not isinstance(b, t.APKSignatureSchemeBlock):
            continue
        try:
            (t.verify_apk_signature_scheme_v2 if b.is_v2() else t.verify_apk_signature_scheme_v3)(b.signers, apk)
            ok = "verified"
        except t.VerificationError as e:
            ok = "NOT verified: %s" % e
        certs = [c for s in b.signers for c in s.signed_data.certificates]
        fps = [hashlib.sha1(c.data).hexdigest() for c in certs]
        print(name, "v%d" % b.version, ok, "cert sha1:", fps)
