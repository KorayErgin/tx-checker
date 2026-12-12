# Düşeş Pazar

Birinci şahıs 3B pazar oyunu. Java projesinden bağımsızdır. Node.js 22.12+ ile bu dizinde çalıştır:

```sh
npm ci
npm run dev
```

Terminaldeki yerel adresi masaüstü tarayıcıda aç. WebGL 2, klavye ve fare gerekir.

## İlk satış

1. **Tab** ile fiyatları karşılaştır; en ucuz ürünler yeşil görünür. **Esc** ile defteri kapat.
2. **WASD** ile yürü, **Shift** ile koş. Fareyi sürükle veya ekrana tıklayıp fareyle etrafa bak. **← →** tuşları da döndürür. **Esc** imleci serbest bırakır.
3. Bir pazarın önünde **E** ile ürün al. **B** çantanı açar.
4. Saat kulesine doğru yürü. Sağdaki sarı tenteli tezgâhta **E** ile birim fiyatını belirle ve **Satışa koy** düğmesine bas.
5. Paneli kapat. Müşteriler sen gezerken de alışveriş yapar. Piyasa fiyatı güvenlidir; daha yüksek fiyat alıcıları caydırabilir.

Günlük kâr hedefi 100 ₺. Saat düğmesinden günü erken bitirebilirsin. Yeni günde fiyatlar ve stoklar yenilenir. Para, stok, satış ilanları ve gün bilgisi aynı tarayıcı ve adresteki yerel depolamaya kaydedilir. **H** veya **?** ile yardımı açabilir ve kaydı sıfırlayabilirsin.

## Doğrulama

```sh
npm test
npm run build
npx playwright install chromium
npx playwright test
```

Google Chrome kuruluysa son iki komut yerine `CHROME_CHANNEL=chrome npx playwright test` kullanılabilir. Tarayıcı testi gerçek arayüz üzerinden karşılaştırma, yürüme, satın alma, fiyat denetimi, satış, kayıt yükleme ve gün değişimini sınar.
