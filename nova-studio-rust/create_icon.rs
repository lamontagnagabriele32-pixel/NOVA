use image::{ImageBuffer, Rgba};

fn main() {
    let mut img: ImageBuffer<Rgba<u8>, Vec<u8>> = ImageBuffer::new(256, 256);

    // Create a simple NOVA logo - purple gradient with "N" letter
    for y in 0..256 {
        for x in 0..256 {
            let dx = x as f32 - 128.0;
            let dy = y as f32 - 128.0;
            let dist = (dx * dx + dy * dy).sqrt();

            // Purple gradient circle
            let alpha = if dist < 120.0 { 255 } else { 0 };
            let r = (138.0 + (dist / 120.0) * 50.0) as u8;
            let g = (43.0 + (dist / 120.0) * 30.0) as u8;
            let b = (226.0 - (dist / 120.0) * 50.0) as u8;

            // Draw a simple "N" shape in the center
            let in_n = (x >= 96 && x <= 104) ||  // Left vertical
                       (x >= 152 && x <= 160) ||  // Right vertical
                       (x >= 104 && x <= 152 && y >= 112 && y <= 120) ||  // Top horizontal
                       (x >= 104 && x <= 152 && y >= 136 && y <= 144);     // Bottom horizontal

            // Diagonal of N
            let in_diag = (y >= 120 && y <= 136) && (x >= 96 + (y - 120) && x <= 104 + (y - 120));

            let is_letter = in_n || in_diag;

            if is_letter && alpha > 0 {
                img.put_pixel(x, y, Rgba([255, 255, 255, 255]));
            } else if alpha > 0 {
                img.put_pixel(x, y, Rgba([r, g, b, alpha]));
            } else {
                img.put_pixel(x, y, Rgba([0, 0, 0, 0]));
            }
        }
    }

    img.save("assets/icons/nova-studio-256.png").unwrap();
    println!("Icon created successfully!");
}
