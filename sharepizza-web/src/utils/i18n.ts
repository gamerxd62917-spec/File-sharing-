export type Lang = 'en' | 'hi';

export const COPY = {
  en: {
    heroTitle: 'Share Anything. Anywhere. Securely.',
    heroSubtitle: 'Fast, private and encrypted peer-to-peer file transfers. No account required.',
    selectFiles: 'Select Files',
    selectFolder: 'Select Folder',
    shareFiles: 'Share Files',
    receiveFiles: 'Receive Files',
    scanQr: 'Scan QR Code',
    dropHint: 'Drag & drop files or entire folders here — or click to browse',
    dropSub: 'Images, videos, audio, docs, archives, code & binary files — no artificial extension limits',
    navHome: 'Home',
    navSend: 'Send',
    navReceive: 'Receive',
    navPrivacy: 'Privacy',
    navFaq: 'FAQ',
    navAbout: 'About',
    startShare: 'Start Encrypted P2P Share',
    acceptTransfer: 'Accept Transfer',
    decline: 'Decline',
    consentNote: 'Files never auto-download. Inspect every file below before accepting.',
    turnDisclosure:
      'When strict NAT/firewalls block direct P2P, encrypted ciphertext may transit a configured TURN relay. Your decryption key stays strictly in the URL #fragment and never reaches any server. SharePizza is private, not anonymous — peers and relays can observe IP addresses.',
    limitations:
      'Browser & Device Note: Folder selection uses webkitdirectory where supported. Large files stream in chunks with WebRTC backpressure, though mobile browser tab suspension or low RAM can interrupt multi-GB transfers.'
  },
  hi: {
    heroTitle: 'कुछ भी साझा करें। कहीं भी। सुरक्षित रूप से।',
    heroSubtitle: 'तेज़, निजी और एन्क्रिप्टेड पीयर-टू-पीयर फ़ाइल ट्रांसफ़र। कोई खाता आवश्यक नहीं।',
    selectFiles: 'फ़ाइलें चुनें',
    selectFolder: 'फ़ोल्डर चुनें',
    shareFiles: 'फ़ाइलें साझा करें',
    receiveFiles: 'फ़ाइलें प्राप्त करें',
    scanQr: 'QR कोड स्कैन करें',
    dropHint: 'फ़ाइलें या पूरा फ़ोल्डर यहाँ ड्रैग-ड्रॉप करें — या ब्राउज़ करने के लिए क्लिक करें',
    dropSub: 'इमेज, वीडियो, ऑडियो, डॉक्यूमेंट, आर्काइव, कोड और बाइनरी फ़ाइलें — कोई सीमा नहीं',
    navHome: 'होम',
    navSend: 'भेजें',
    navReceive: 'प्राप्त करें',
    navPrivacy: 'गोपनीयता',
    navFaq: 'FAQ',
    navAbout: 'हमारे बारे में',
    startShare: 'एन्क्रिप्टेड P2P शेयर शुरू करें',
    acceptTransfer: 'ट्रांसफ़र स्वीकार करें',
    decline: 'अस्वीकार करें',
    consentNote: 'फ़ाइलें अपने आप डाउनलोड नहीं होतीं। स्वीकार करने से पहले सभी फ़ाइलें जांचें।',
    turnDisclosure:
      'जब कड़ा NAT/फ़ायरवॉल सीधे P2P को रोकता है, तो केवल एन्क्रिप्टेड डेटा कॉन्फ़िगर TURN रिले से जा सकता है। डिक्रिप्शन कुंजी केवल URL #fragment में रहती है और कभी सर्वर तक नहीं पहुँचती।',
    limitations:
      'ब्राउज़र और डिवाइस नोट: फ़ोल्डर चयन समर्थित ब्राउज़रों में webkitdirectory का उपयोग करता है। बड़े ट्रांसफ़र के दौरान टैब को खुला रखें।'
  }
} as const;
