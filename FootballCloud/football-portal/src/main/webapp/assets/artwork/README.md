# 首页装饰插画

`football-cloud-welcome.png` 是2026-11-02通过内置imagegen生成的AI辅助装饰图，1536×1024 RGBA，保留透明通道。它表现足球、微型球场和看台弧线，不代表实际球队、比赛、统计或球员身份；不替换既有照片、头像和来源台账。

使用位置：首页欢迎区。装饰图使用空alt和固定尺寸，入口文字与操作均保留为HTML；图片不可用时仍能导航。原生成文件复制到本项目，运行时仅引用此目录内资源。

生成方式：内置 `image_gen.imagegen`，新图，transparent_background=true。未调用CLI或外部图片服务。

最终提示词：

> Use case: stylized-concept. Asset type: one transparent decorative hero illustration for an existing Chinese football data and simulation web portal, Football Cloud. Create ONE cohesive sculptural still life, not a contact sheet: a finely detailed white football with dark deep-green geometric seams, a small curved miniature football pitch made from frosted mint glass, a restrained brushed lavender metal arc suggesting a stadium and a few small warm ivory tactile markers. Refined editorial 3D illustration, matte ceramic and translucent acrylic materials, subtle realistic texture, soft diffuse studio light, sophisticated rather than toy-like. Compact horizontal composition, about 3:2 width-to-height, entire sculptural object fully visible with generous transparent margin, grounded delicate contact shadows but absolutely transparent background. Designed to sit to the right of a Chinese welcome headline on both off-white and charcoal-purple interface backgrounds. Palette follows a purple-accented football product: lavender #b49adc, muted forest green #426c58, pale mint #bcd8c4, porcelain #f0f3ef. No neon, no gradients as a backdrop, no text, no letters, no logos, no people, no team crests, no screenshot or website mockup, no checkerboard drawn into the image. Keep all edges clean and preserve genuine alpha transparency.
