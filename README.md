# WhatsApp INVITER Extractor - V1.0 MVP

Premye vèsyon sous-kòd Android la. Li pèmèt chwazi plizyè screenshot epi sèvi ak Google ML Kit OCR pou chèche liy ki gen etikèt `INVITER`, retire doublon, konsève lòd rezilta OCR yo, epi kopye rapò a.

## Sa V1.0 fè
- Chwazi plizyè imaj atravè Android Photo Picker / document picker.
- OCR lokal sou aparèy la avèk ML Kit Latin.
- Chèche mo `INVITER` san sansiblite majiskil/miniskil.
- Eseye pran non ki sou menm liy lan. Si etikèt la separe, li chèche yon liy ki toupre sou menm wotè.
- Retire doublon san chanje premye aparisyon an.
- Montre total ak antre ki bezwen verifikasyon.
- Kopye rezilta yo pou kole nan Excel oswa Google Sheets.

## Limit MVP
- OCR pa ka garanti li byen non ki twò piti, flou, koupe, oswa sou yon liy diferan. Verifye antre yo avan ou itilize lis la.
- Rekonesans non ki sou yon liy apa ak etikèt la se yon premye heuristik. Li bezwen teste ak screenshot WhatsApp reyèl pou ajiste distans ak pozisyon.
- Live Scanner / Accessibility Service poko enkli nan V1.0. Se pwochen modil la, apre tès OCR screenshot yo.
- Aplikasyon an pa efase, pa modifye, ni pa li baz done kontak telefòn ou.

## Ouvri pwojè a
1. Enstale Android Studio sou yon òdinatè.
2. Dekonprese pwojè a.
3. Nan Android Studio, chwazi Open epi ouvri folder `WhatsAppInvokerExtractor`.
4. Kite Gradle Sync fini.
5. Konekte telefòn Android la ak USB debugging aktive, oswa itilize yon emulator.
6. Chwazi Run pou enstale aplikasyon an.

## Konfigirasyon
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21
- Compile SDK: 35
- Min SDK: 26 (Android 8.0+)
- ML Kit Text Recognition: 16.0.1

Pwojè sa a se sous-kòd. Li poko yon APK konpile.

## Konpile APK san Android Studio (GitHub Actions)

Pwojè a gen yon workflow GitHub Actions ki ka konstwi APK la nan cloud:
1. Kreye yon repository GitHub vid.
2. Upload tout fichye ak folder pwojè `WhatsAppInvokerExtractor` nan repository a, nan rasin li.
3. Louvri tab **Actions**.
4. Chwazi **Build Android APK**, epi peze **Run workflow** si li pa lanse otomatikman apre upload.
5. Lè workflow la fini ak siksè, ouvri rezilta workflow la, desann nan **Artifacts**, epi telechaje `WhatsApp-INVITER-Extractor-debug`.
6. Dekonprese ZIP artifact la. Anndan w ap jwenn `app-debug.apk`.
7. Voye APK la sou telefòn Android la, ouvri li, epi otorize enstalasyon aplikasyon ki soti nan sous sa a si Android mande sa.

Nòt: GitHub Actions konstwi APK la. Li pa enstale aplikasyon an otomatikman sou telefòn nan. Premye APK sa a se yon build debug pou tès, li pa yon vèsyon Play Store.
