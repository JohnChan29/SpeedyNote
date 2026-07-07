# PDF Note Android App

> 极致性能、极致兼容、极致审美的 Android PDF 笔记应用

[![API](https://img.shields.io/badge/API-21%2B-brightgreen.svg)](https://developer.android.com/about/versions/lollipop)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

## 项目亮点

- **极致性能**：原生 C++ PDF 渲染引擎（PDFium），LRU Bitmap 缓存，协程异步处理
- **极致兼容**：支持 Android 5.0+（API 21），动态颜色适配 Material 3，深色/浅色/AMOLED 主题
- **极致审美**：Material 3 设计语言，流畅动画过渡，精致交互细节

## 项目结构

```
PDFNote/
├── app/                          # 主应用模块
│   └── src/main/
│       ├── java/com/pdfnote/app/
│       │   ├── MainActivity.kt           # 主 Activity + Navigation
│       │   └── PDFNoteApplication.kt     # Application 入口
│       ├── AndroidManifest.xml
│       └── res/                          # 资源文件
├── core/                         # 核心模块
│   ├── renderer/                 # PDF 渲染引擎
│   │   ├── src/main/java/
│   │   │   ├── PdfRenderer.kt            # PDF 渲染器（JNI 桥接）
│   │   │   └── BitmapCache.kt            # LRU 位图缓存
│   │   └── src/main/cpp/                 # 原生 C++ 实现
│   │       ├── CMakeLists.txt
│   │       ├── pdf_renderer.cpp          # JNI 接口
│   │       ├── pdf_renderer.h
│   │       └── pdf_renderer_impl.cpp     # PDFium 封装
│   ├── annotations/              # 标注引擎
│   │   └── src/main/java/
│   │       ├── Annotations.kt            # 标注数据模型
│   │       └── AnnotationEngine.kt       # 标注渲染引擎
│   └── storage/                  # 本地存储
│       └── src/main/java/
│           ├── PDFNoteDatabase.kt        # Room 数据库
│           ├── dao/                      # 数据访问对象
│           ├── entity/                   # 实体类
│           └── repository/               # 数据仓库
├── ui/                           # UI 模块
│   ├── theme/                    # 主题系统
│   │   └── src/main/java/
│   │       ├── Theme.kt                  # Material 3 主题
│   │       └── Type.kt                   # 字体排版
│   ├── components/               # 通用组件
│   ├── viewer/                   # PDF 查看器
│   │   └── src/main/java/
│   │       ├── PdfViewerScreen.kt        # 查看器界面
│   │       ├── PdfViewerViewModel.kt     # 查看器状态管理
│   │       └── AnnotationToolbar.kt      # 标注工具栏
│   └── home/                     # 主页
│       └── src/main/java/
│           ├── HomeScreen.kt             # 主页界面
│           └── HomeViewModel.kt          # 主页状态管理
├── gradle/
│   └── libs.versions.toml        # 版本目录
├── build.gradle.kts              # 根构建文件
├── settings.gradle.kts           # 项目设置
└── .github/workflows/
    └── ci.yml                    # CI/CD 配置
```

## 技术栈

| 技术 | 用途 |
|------|------|
| Kotlin | 主开发语言 |
| Jetpack Compose | 声明式 UI |
| Material 3 | 设计系统 |
| Room | 本地数据库 |
| Coroutines + Flow | 异步处理 |
| PDFium (C++) | PDF 渲染引擎 |
| Navigation Compose | 页面导航 |
| KSP | 注解处理 |

## 构建与运行

```bash
# 克隆项目
git clone https://github.com/your-repo/PDFNote.git
cd PDFNote

# 构建 Debug 版本
./gradlew assembleDebug

# 安装到设备
./gradlew installDebug

# 运行测试
./gradlew test

# 代码检查
./gradlew lint
```

## 核心特性

### PDF 渲染
- 基于 PDFium 的原生 C++ 渲染引擎
- 多级 Bitmap 缓存（内存 + 磁盘）
- 按需加载，支持大文件
- 文本搜索与高亮

### 标注系统
- 画笔/高亮/文本/形状/便签
- 8 种颜色快速切换
- 撤销/重做支持
- 标注数据持久化

### 文件管理
- 本地 PDF 导入
- 收藏与分类
- 最近打开记录
- 文件夹管理

### UI 设计
- Material 3 动态颜色
- 流畅页面转场动画
- 深色/浅色/AMOLED 主题
- 优化的手势交互

## 开发规范

- 最低支持 Android 5.0（API 21）
- 使用 Kotlin Coroutines 处理异步
- Room 数据库操作必须在协程中执行
- Compose 组件使用 Material 3 组件库
- 提交信息遵循 Conventional Commits 规范

## License

```
Copyright 2024 PDF Note Team

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
