"""Makes the sample bank statements the tests read: python3 iphone/make_pdfs.py
Every name, number and amount is made up. The text is written in the order the banks' own files write it:
some values before their labels, and the row number last. Positions and page sizes follow the real files."""
import os, zlib

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/test/resources")


class Page:
    """Text placed by its distance from the left and from the top, in the order the bank writes it.
    Siddhartha, Nabil and Sanima print sideways on a page that is then turned."""
    def __init__(self, size, turned=True): self.ops, self.size, self.turned = [], size, turned

    def text(self, x, y, s, size=None):
        s = s.replace("\\", r"\\").replace("(", r"\(").replace(")", r"\)")
        at = f"0 1 -1 0 {y} {x}" if self.turned else f"1 0 0 1 {x} {round(842 - y, 1)}"
        self.ops.append(f"BT /F1 {size or self.size} Tf {at} Tm ({s}) Tj ET")

    def texts(self, y, *parts):
        for x, s in parts: self.text(x, y, s)


def save(name, pages, made):
    objs = ["<< /Type /Catalog /Pages 2 0 R >>",
            f"<< /Type /Pages /Count {len(pages)} /Kids [{' '.join(f'{5 + 2 * i} 0 R' for i in range(len(pages)))}] >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
            f"<< /Producer (Sample) /CreationDate (D:{made}) >>"]
    objs = [o.encode() for o in objs]
    for i, p in enumerate(pages):
        body = zlib.compress("\n".join(p.ops).encode("latin-1"))
        objs.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {900 if p.turned else 595} 842] /Rotate {90 if p.turned else 0} /Resources << /Font << /F1 3 0 R >> >> /Contents {6 + 2 * i} 0 R >>".encode())
        objs.append(f"<< /Length {len(body)} /Filter /FlateDecode >>\nstream\n".encode() + body + b"\nendstream")
    out, at = b"%PDF-1.5\n%\xe2\xe3\xcf\xd3\n", []
    for n, o in enumerate(objs, 1): at.append(len(out)); out += f"{n} 0 obj\n".encode() + o + b"\nendobj\n"
    xref = len(out)
    out += f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode() + b"".join(f"{a:010d} 00000 n \n".encode() for a in at)
    out += f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R /Info 4 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    open(os.path.join(OUT, name + ".pdf"), "wb").write(out)


def siddhartha():
    def page(n):
        p = Page(8); p.texts(222.3, (164.5, "Transaction Date"), (315, "Description"), (448.3, "Withdraw"), (571.4, "Deposit"), (695.5, "Balance"), (78.3, "S.N"))
        p.text(720.8, 39.5, f"Page : {n}", 10)
        return p
    def row(p, y, n, day, about, out, inn, bal):
        p.text(157.9 if n else 174.5, y, day)
        for i, l in enumerate(about): p.text(270.8 + 18 * i, round(y + 9.3 * i - (4.7 if len(about) > 1 else 0), 1), l)
        p.texts(y, (463.7 if out == "-" else 452.8, out), (583.7, inn), (690, bal))
        if n: p.text(82.8, y, str(n))
    a, b = page(1), page(2)
    a.text(671.2, 82.8, "SAMPLE PERSON"); a.text(279.3, 105.5, "ACCOUNT STATEMENT", 16)
    for x, y, s in ((64, 139.3, "From :"), (100, 138.8, "18-12-2026"), (88, 160.3, "25-12-2026"), (64, 160.3, "To :"), (590, 161.3, "A/C Type :"), (659, 160.8, "SVZA"), (590, 186.3, "Currency :"), (661, 185.8, "NPR"),
                    (591, 138.3, "A/C No. :"), (651, 137.8, "00000000000"), (63, 186.3, "Interest rate :"), (145, 185.8, "2.75"), (281, 137.3, "Accrued Interest :"), (387, 136.8, "1.00"),
                    (281, 161.3, "Opening Balance :"), (391, 160.8, "46,259.50"), (280, 186.3, "Closing Balance :"), (386, 185.8, "44,719.50")): a.text(x, y, s)
    esewa = ["Fund Trf to NABIL BANK LTD (ESEW-", "Utility Payment, FUN"]
    row(a, 251.3, 0, "2026-12-18", ["Opening Balance"], "-", "-", "46,259.50")
    row(a, 271.3, 1, "2026-12-18 00:00:00", ["Fund Trf frm NABIL BANK LTD -", "LAW:100000000000 FUN"], "-", "100.00", "46,359.50")
    row(a, 291.3, 2, "2026-12-23 00:00:00", esewa, "1,000.00", "-", "45,359.50")
    row(b, 251.3, 3, "2026-12-24 00:00:00", esewa, "100.00", "-", "45,259.50")
    row(b, 271.3, 4, "2026-12-25 00:00:00", esewa, "190.00", "-", "45,069.50")
    row(b, 291.3, 5, "2026-12-25 00:00:00", ["Fund Trf to A/C PAYABLE IBFT (IN-", "10000001ABcd,Mob FUN"], "350.00", "-", "44,719.50")
    row(b, 311.3, 0, "2026-12-25", ["Closing Balance"], "-", "-", "44,719.50")
    b.text(40, 841.7, "It is understood and agreed that unless we/the bank receive notice in writing of any exception")
    return [a, b]


def nabil_like(opening, closing, cheque, rows, end):
    """Nabil's layout. Sanima's text comes in the same order, so it is taken to look the same."""
    p = Page(12); p.text(322.1, 105.5, "Electronic Account Statement", 16)
    for x, y, s in ((197, 161.1, "SAMPLE PERSON"), (40, 162.6, "Account Holder's Name :"), (197, 182.6, "000000000000000"), (40, 182.6, "Account Number :"), (610, 162.1, "2026-12-18"), (490, 162.6, "From Date :"),
                    (610, 183.6, "2026-12-25"), (490, 183.6, "To Date :"), (40, 265.6, "Currency Code :"), (197, 265.6, "NPR"), (40, 219.6, "Account Interest Rate:"), (197, 219.6, "2.75%"), (40, 242.6, "Accrued Interest :"), (197, 242.6, "1.00"),
                    (490, 222.6, "Opening Balance :"), (610, 222.6, opening), (490, 246.6, "Closing Balance :"), (610, 246.6, closing)): p.text(x, y, s)
    p.texts(309.6, (134.3, "Transaction Date"), (275, "Description"), (505, "Withdraw"), (616.2, "Deposit"), (724.8, "Balance"), (70, "S.N"), *([(381, "Cheque Number")] if cheque else []))
    def edge(y, name, bal): p.texts(y, (149.3, "2026-12-18" if name[0] == "O" else "2026-12-25"), (259, name), (528, "-"), (634.5, "-"), (728.1, bal))
    edge(333.6, "Opening Balance", opening); y = 353.6
    for n, (day, about, out, inn, bal) in enumerate(rows, 1):
        p.text(124.3 if " " in day else 149.3, y - 4.9, day)
        for i, l in enumerate(about): p.text(271.6, round(y - 4.9 + 14 * i, 1), l)
        p.texts(y, (528 if out == "-" else 515, out), (634.5, inn), (728.1, bal), (76.7, str(n)))
        y = round(y + 14 * len(about) + 6, 1)
    edge(y, "Closing Balance", closing); p.text(40, 841.7, end)
    return [p]


def nabil():
    return nabil_like("250.00", "200.00", True, [("2026-12-25 00:00:00", ["eSewa Load", "9800000000,", "300000003"], "50.00", "-", "200.00")], "For a certified statement, please visit your nearest Nabil branch.")


def sanima():
    return nabil_like("20,000.00", "21,250.00", False, [("2026-12-25", ["for rent,ABCDNPKA;"], "5,010.00", "-", "21,250.00"), ("2026-12-25", ["ESEWA,100000002,"], "740.00", "-", "26,260.00"),
        ("2026-12-23", ["ABCDNPKA-100000003:"], "-", "7,000.00", "27,000.00")], "This is a sample.")


def gime():
    p = Page(8, turned=False); p.text(50, 75.3, "Electronic Account Statement", 11)
    for y, l, v in ((98.5, "Account Name", "SAMPLE PERSON"), (113.5, "Account Number", "00000000000000"), (128.5, "Account Currency", "NPR"), (143.5, "Interest Rate", "2.75%")): p.text(50, y, l, 9); p.text(150, y, v, 9)
    for x, s in ((368, "From"), (398, "18-12-2026"), (463, "To"), (480, "25-12-2026")): p.text(x, 75.3, s, 11)
    for y, l, v in ((98.5, "Opening Balance", "0.00"), (113.5, "Closing Balance", "349.75"), (128.5, "Accrued Interest", "1.00")): p.text(420, y, l, 9); p.text(500, y, v, 9)
    p.texts(167.5, (50, "TXN Date"), (120, "Value Date"), (180, "Description"), (300, "Remarks"), (385, "Withdraw"), (450, "Deposit"), (510, "Balance"))
    p.texts(197.5, (50, "2026-12-23"), (118, "2026-12-23"), (176, "MOS::ECOMTOPUP"), (292, "ABC0000000:98")); p.text(292, 208.3, "00000000:500:FE"); p.texts(197.5, (375, "500.25"), (438, "-"), (496, "349.75"))
    p.texts(241.5, (50, "2026-12-23"), (118, "2026-12-23"), (176, "WD:1700000000000:GLBBNP")); p.text(176, 252.3, "KA"); p.texts(241.5, (292, "00"), (375, "-"), (438, "850.00"), (496, "850.00"))
    p.texts(807.5, (55, "Records: 2 of 2"), (533, "Page: 1 of 1"))
    return [p]


for bank in (siddhartha, nabil, gime, sanima): save(bank.__name__, bank(), "20261225211846+05'45'")
