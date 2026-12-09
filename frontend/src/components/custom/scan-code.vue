<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue';
import { NButton, NInput, NModal, useMessage } from 'naive-ui';

defineOptions({
  name: 'ScanCode'
});

const emit = defineEmits<{
  (e: 'scanned', value: string): void;
}>();

interface DetectedBarcode {
  rawValue: string;
}

interface BarcodeDetectorLike {
  detect: (source: HTMLVideoElement) => Promise<DetectedBarcode[]>;
}

interface BarcodeDetectorCtor {
  new (options?: { formats?: string[] }): BarcodeDetectorLike;
}

const message = useMessage();
const visible = ref(false);
const manualValue = ref('');
const starting = ref(false);
const video = ref<HTMLVideoElement | null>(null);
let stream: MediaStream | null = null;
let timer: number | null = null;

function stopCamera() {
  if (timer != null) {
    window.clearInterval(timer);
    timer = null;
  }
  stream?.getTracks().forEach(track => track.stop());
  stream = null;
  if (video.value) video.value.srcObject = null;
}

function close() {
  visible.value = false;
  stopCamera();
}

async function startCamera() {
  const Detector = (window as unknown as { BarcodeDetector?: BarcodeDetectorCtor }).BarcodeDetector;
  if (!Detector) {
    message.warning('当前浏览器不支持摄像头扫码，可手动输入编码');
    return;
  }
  if (!navigator.mediaDevices?.getUserMedia) {
    message.warning('无法访问摄像头，可手动输入编码');
    return;
  }
  starting.value = true;
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: 'environment' }
    });
    if (!video.value) return;
    video.value.srcObject = stream;
    await video.value.play();
    const detector = new Detector({
      formats: ['qr_code', 'code_128', 'ean_13', 'code_39', 'itf']
    });
    timer = window.setInterval(async () => {
      if (!video.value || video.value.readyState < 2) return;
      const codes = await detector.detect(video.value).catch(() => []);
      const value = codes[0]?.rawValue?.trim();
      if (value) {
        close();
        emit('scanned', value);
      }
    }, 350);
  } catch {
    message.error('摄像头启动失败，请检查权限或手动输入');
    stopCamera();
  } finally {
    starting.value = false;
  }
}

function open() {
  manualValue.value = '';
  visible.value = true;
  startCamera();
}

function submitManual() {
  const value = manualValue.value.trim();
  if (!value) {
    message.warning('请输入编码');
    return;
  }
  close();
  emit('scanned', value);
}

onBeforeUnmount(stopCamera);
</script>

<template>
  <NButton secondary @click="open">扫码</NButton>
  <NModal v-model:show="visible" preset="card" title="扫码查询" class="w-420px" @after-leave="stopCamera">
    <div class="flex flex-col gap-12px">
      <div class="relative overflow-hidden rounded-8px bg-black" style="aspect-ratio: 4 / 3">
        <video ref="video" class="size-full object-cover" playsinline muted />
        <div v-if="starting" class="absolute inset-0 flex items-center justify-center text-13px text-white">
          正在启动摄像头…
        </div>
      </div>
      <div class="text-12px text-gray-500">将条码/二维码对准摄像头；不支持扫码时可手动输入编码。</div>
      <div class="flex gap-8px">
        <NInput v-model:value="manualValue" placeholder="手动输入编码" @keyup.enter="submitManual" />
        <NButton type="primary" @click="submitManual">查询</NButton>
      </div>
    </div>
  </NModal>
</template>
