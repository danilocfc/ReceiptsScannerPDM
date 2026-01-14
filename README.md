# Receipt Scanner App

> Aplicativo Android inteligente para escanear e gerenciar recibos usando ML Kit Text Recognition

![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-0095D5?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpack-compose&logoColor=white)
![ML Kit](https://img.shields.io/badge/ML%20Kit-FF6F00?style=for-the-badge&logo=google&logoColor=white)

## Visão Geral

Receipt Scanner é um aplicativo Android que utiliza o ML Kit do Google para extrair automaticamente texto de imagens de recibos, analisar itens, tarifas e totais de forma inteligente, e manter um histórico completo de compras.

### Funcionalidades Principais

- **Câmera & Galeria** - Capture recibos diretamente ou importe da galeria
- **OCR Inteligente** - Reconhecimento de texto ML Kit com pré-processamento avançado
- **Análise Inteligente** - Extração tabular usando análise de coordenadas
- **Detecção de Tarifas** - Identifica automaticamente impostos, gorjetas e taxas de serviço
- **Histórico de Compras** - Salve e gerencie registros de recibos com armazenamento persistente
- **UI Moderna** - Desenvolvido com Jetpack Compose e Material Design 3

---

##  Capturas de Tela

<div align="center">
  <table>
    <tr>
      <td align="center">
        <img src="https://github.com/user-attachments/assets/52541a4e-4067-44ef-b76e-15fa1bb51072" width="200" alt="Tela Principal"/>
        <br />
        <sub><b>Tela inicial</b></sub>
      </td>
      <td align="center">
        <img src="https://github.com/user-attachments/assets/f004ce5e-e21a-48c4-9265-b9da5c1bd09f" width="200" alt="Scanner de Recibo"/>
        <br />
        <sub><b>Scanner de Recibo</b></sub>
      </td>
    </tr>
    <tr>
      <td align="center">
        <img src="https://github.com/user-attachments/assets/f4d4e199-95ff-4fe1-8562-1a291f24b14d" width="200" alt="Itens Extraídos"/>
        <br />
        <sub><b>Dialog para salvar recibo</b></sub>
      </td>
      <td align="center">
        <img src="https://github.com/user-attachments/assets/04dce6fc-1c6b-4ece-b719-3e1afe2146cb" width="200" alt="Histórico de Compras"/>
        <br />
        <sub><b>Histórico de Compras</b></sub>
      </td>
    </tr>
  </table>
</div>






## Video

##### Para acessar o vídeo demonstração clique [aqui](https://youtube.com/shorts/TfhUpK3bJDY?feature=share).
---

## Tecnologias Utilizadas

### Framework Core
- **Kotlin 1.9+** - Linguagem de programação principal
- **Jetpack Compose** - Framework declarativo moderno para UI
- **Material Design 3** - Componentes de design mais recentes

### ML & Processamento de Imagem
- **Google ML Kit Text Recognition** (`play-services-mlkit-text-recognition:19.0.0`)
  - Motor OCR on-device (sem necessidade de internet)
  - Otimizado para alfabeto latino
  - Detecção de texto em tempo real
- **CameraX** (`camera-camera2:1.3.1`) - API moderna para captura de imagens
- **ExifInterface** - Correção automática de orientação de imagens
- **Processamento Customizado de Imagens**
  - Conversão para escala de cinza
  - Ajuste de contraste (fator 1.5x)
  - Otimização de resolução (máximo 2048px)

### Gerenciamento de Dados
- **Gson 2.10.1** - Serialização/deserialização JSON
- **SharedPreferences** - Armazenamento local para histórico
- **Coil 2.5.0** - Carregamento eficiente de imagens

### Componentes de UI
- **Material Icons Extended** - Conjunto rico de ícones incluindo indicadores de tarifas
- **Lazy Layouts** - Listas roláveis eficientes
- **State Management** - Atualizações reativas de UI com Compose state

---

## Pipeline de Processamento de Texto

### 1. **Pré-processamento de Imagem**

Antes da análise OCR, as imagens passam por várias etapas de melhoria:

```
Imagem Original 
    ↓
Correção de Rotação (EXIF)
    ↓
Otimização de Resolução (max 2048px)
    ↓
Conversão para Escala de Cinza
    ↓
Aumento de Contraste (1.5x)
    ↓
ML Kit Text Recognition
```

#### Detalhes das Melhorias:

**Correção de Rotação EXIF:**
- Detecta orientação da foto automaticamente
- Rotaciona imagem para posição correta
- Evita leitura invertida ou lateral

**Otimização de Resolução:**
- Redimensiona imagens grandes para 2048px (lado maior)
- Mantém proporções originais
- Reduz uso de memória sem perder qualidade de leitura

**Conversão para Escala de Cinza:**
```kotlin
gray = (0.299 * R + 0.587 * G + 0.114 * B)
```
- Remove informações de cor desnecessárias
- Melhora contraste entre texto e fundo
- Facilita detecção de caracteres

**Aumento de Contraste:**
```kotlin
newGray = ((gray - 128) * 1.5 + 128).coerceIn(0, 255)
```
- Amplifica diferenças entre texto e fundo
- Torna letras mais legíveis para o OCR

---

### 2. **Análise Tabular com Coordenadas**

Após o ML Kit extrair o texto, o app usa **análise espacial** para entender a estrutura do recibo:

#### **Coleta de Elementos com Posição:**
```kotlin
TextElement {
    text: "Apple"
    centerX: 50.0
    centerY: 100.0
}
```

Cada palavra detectada é armazenada com suas coordenadas X (horizontal) e Y (vertical).

#### **Agrupamento por Linhas:**
```
Tolerância Y = 15px

Se |elementoA.centerY - elementoB.centerY| < 15px
    → Mesma linha
```

Palavras com Y similar (±15px) são agrupadas na mesma linha horizontal.

#### **Ordenação Horizontal:**
```
Linha: ["Apple", "0.515", "kg", "$3.50", "1.80"]
         ↓        ↓        ↓      ↓       ↓
         X=50    X=150   X=200  X=250   X=400
```

Dentro de cada linha, elementos são ordenados por posição X (esquerda → direita).

#### **Identificação de Colunas:**

```
┌────────────────────────────────────┐
│ Nome do Item        │    Preço     │
│ (esquerda)          │  (direita)   │
│ X < 300             │  X > 300     │
└────────────────────────────────────┘
```

O algoritmo identifica:
- **Coluna de preços** → elemento com maior X na linha
- **Coluna de nomes** → todos os elementos à esquerda do preço

---

### 3. **Detecção em Duas Passagens**

#### **Passagem 1: Encontrar o TOTAL**

```kotlin
Regex: \b(total|grand\s*total|amount\s*due|balance\s*due)\b
```

Procura por palavras-chave de total e salva a posição Y dessa linha.

**Prioridade:**
1. TOTAL / GRAND TOTAL / AMOUNT DUE
2. SUBTOTAL (se não encontrar total)
3. Soma dos itens (último recurso)

#### **Passagem 2: Processar Itens ANTES do Total**

```kotlin
for (linha in linhas.ordenadoPorY()) {
    if (linha.Y >= totalLineY) break  // PARA aqui!
    
    processar(linha)
}
```

Isso garante que informações após o total (cartão de crédito, "obrigado", URLs) sejam **ignoradas**.

---

### 4. **Filtros e Validações**

#### **Keywords de Exclusão (Não são itens):**
```
"receipt", "thank", "store", "address", "phone"
"cash", "change", "card", "credit", "visa"
"cashier", "date", "time", "www", ".com"
```

#### **Keywords de Tarifas (São incluídas, mas marcadas):**
```
"tax", "sales tax", "gst", "hst", "pst", "vat"
"service", "tip", "gratuity"
"fee", "charge", "surcharge"
"delivery", "shipping", "handling"
```

#### **Padrão de Preço:**
```regex
^\$?\d+\.\d{2}$

Exemplos válidos:
✅ $12.99
✅ 12.99
✅ 0.50
❌ 12.9 (faltando centavos)
❌ $12 (sem decimais)
```
---


## 📊 Exemplo de Processamento

### Entrada (Imagem do Recibo):
```
        COUNTDOWN
    countdown.co.nz
9554 Belfast PH: 03 323 7075

Apple Simply Red Ma
0.515 kg NET @ $3.50/kg     1.80
Mini Square Cheese 8pk      3.84
Tax                         0.77
---------------------------------
TOTAL                      $6.41
CASH                      $10.00
CHANGE                     $3.59
```

### Saída Processada:
```json
{
  "storeName": "COUNTDOWN countdown.co.nz",
  "items": [
    {
      "name": "Apple Simply Red Ma 0.515 kg NET @ $3.50/kg",
      "price": 1.80,
      "isFee": false
    },
    {
      "name": "Mini Square Cheese 8pk",
      "price": 3.84,
      "isFee": false
    },
    {
      "name": "Tax",
      "price": 0.77,
      "isFee": true
    }
  ],
  "total": 6.41
}
```

**Note que:**
- ✅ CASH, CHANGE e linhas após TOTAL foram ignoradas
- ✅ Tax foi identificado como tarifa (isFee: true)
- ✅ Total extraído corretamente ($6.41)

---

## Como Usar

### Pré-requisitos
- Android Studio Hedgehog | 2023.1.1 ou superior
- Android SDK 24 (Android 7.0) ou superior
- Dispositivo/Emulador com câmera

### Instalação

1. Clone o repositório:
```bash
git clone https://github.com/seu-usuario/receipt-scanner-app.git
cd receipt-scanner-app
```

2. Abra o projeto no Android Studio

3. Adicione as dependências no `build.gradle.kts`:
```kotlin
dependencies {
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")
    implementation("androidx.camera:camera-camera2:1.3.1")
    implementation("androidx.camera:camera-lifecycle:1.3.1")
    implementation("androidx.camera:camera-view:1.3.1")
    implementation("com.google.code.gson:gson:2.10.1")
    // ... outras dependências
}
```

4. Configure o FileProvider no `AndroidManifest.xml`:
```xml
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/file_paths" />
</provider>
```

5. Crie `res/xml/file_paths.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <files-path name="my_images" path="/" />
</paths>
```

6. Build e execute.
