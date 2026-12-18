# SaifSpace v2 — নিজস্ব engine পরিকল্পনা (2026-12-18)

Saif-এর নির্দেশ: অন্যের engine-এর উপর নির্ভর না করে নিজস্ব engine, সবকিছু নতুন করে সাজানো।
কারণ: virtualization engine (NewBlackbox) দিয়ে clone install হয় কিন্তু খোলে না / সাদা স্ক্রিন,
hook batch যোগ করলে আগের চলা clone-ও ভেঙেছে, rollback-এও আগের অবস্থা।

## তিনটি সম্ভাব্য পথ

### A. Android Work Profile ভিত্তিক নিজস্ব engine (সুপারিশ)
- Android-এর নিজস্ব managed profile ব্যবস্থা: SaifSpace profile owner হয়ে একটি আলাদা
  profile তৈরি করে, clone অ্যাপ সেখানে native install হয়, native-ভাবেই খোলে।
- সুবিধা: অ্যাপ আসল ডিভাইসেই চলে (আলাদা account/data), সাদা স্ক্রিনের কারণটাই থাকে না,
  running notification লাগে না, Google sign-in profile-এর ভেতরে স্বাভাবিক,
  banking অ্যাপও সাধারণত চলে, কোনো তৃতীয় পক্ষের engine নয় — পুরোটা আমাদের code,
  শুধু Android-এর public API।
- সীমা (সৎভাবে): একটাই profile (একাধিক space নয়, তবে profile-এর ভেতরে অনেক অ্যাপ),
  প্রথমবার system provisioning-এ Saif-কে কয়েকটা tap দিতে হবে,
  profile-এ অ্যাপ বসাতে Play Store / system installer লাগে — signature আলাদা APK
  পাশাপাশি বসানো যাবে না, কিছু OEM-এ profile সীমাবদ্ধতা থাকতে পারে।
- Island / Shelter এই পথেই চলে এবং নির্ভরযোগ্যভাবে অ্যাপ খোলে।

### B. Virtualization engine শূন্য থেকে নিজে লেখা
- Stub activity/service/provider, package manager proxy, process management —
  BlackBox-জাতীয় engine-এর আকার দশ হাজার লাইন, বছরের পর বছর tuning।
- ঝুঁকি: মাসের পর মাস কাজের পরও একই সাদা স্ক্রিন, Android 17-এ অনিশ্চিত।
- সুপারিশ নয়।

### C. দুটোই: Work Profile প্রধান + পুরনো space গৌণ
- নির্ভরযোগ্য clone profile-এ, পরীক্ষামূলক space আগের মতো।
- জটিলতা বেশি, দুটো ব্যবস্থা রক্ষণাবেক্ষণ।

## A পথের ধাপ
1. নতুন project কাঠামো: Kotlin, একটাই app module, কোনো engine module নয়।
   Package একই bd.info.saif.space, একই Tarique signing, একই logo/brand/design language।
2. Profile provisioning: DeviceAdminReceiver + ACTION_PROVISION_MANAGED_PROFILE,
   profile তৈরি হলে SaifSpace-এর profile copy নিজেকে enable করে।
3. Home: profile-এর অ্যাপ তালিকা (LauncherApps + CrossProfileApps), tap-এ native launch,
   অ্যাপ যোগ করা (Play Store / system installer দিয়ে profile-এ install),
   pause/resume profile, profile মুছে ফেলা।
4. আগের UI/design language হুবহু: এক লাইনের header, inline search, compact card,
   premium vector icon, Dark/Light/Device, English-only।
5. প্রতিটা ধাপে Saif-এর ফোনে টেস্ট: profile তৈরি → Telegram/Facebook profile-এ
   install → খোলে কিনা → দ্বিতীয় account login।
6. পুরনো repo-তে v2 branch / নতুন release; পুরনো build latest-এ থাকবে যতক্ষণ
   v2 ফোনে প্রমাণিত না হয়।

## যা থাকবে না
- Device identity spoofing, anti-detection, fake location, VPN — আগের মতোই বাদ।
- Companion অ্যাপ অনুমানে install — বাদ।
- Running notification — লাগবেই না।
