-- JewelWise MySQL starter schema and 70-product catalogue
-- MySQL 8.0+
-- No source or sample-status columns are included.
CREATE DATABASE IF NOT EXISTS jewelwise CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE jewelwise;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS product_usage_types;
DROP TABLE IF EXISTS product_outfits;
DROP TABLE IF EXISTS product_materials;
DROP TABLE IF EXISTS usage_types;
DROP TABLE IF EXISTS outfits;
DROP TABLE IF EXISTS materials;
DROP TABLE IF EXISTS products;
DROP TABLE IF EXISTS categories;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE categories (
  category_id INT AUTO_INCREMENT PRIMARY KEY,
  category_name VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE materials (
  material_id INT AUTO_INCREMENT PRIMARY KEY,
  material_name VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE outfits (
  outfit_id INT AUTO_INCREMENT PRIMARY KEY,
  outfit_name VARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE usage_types (
  usage_type_id INT AUTO_INCREMENT PRIMARY KEY,
  type_name VARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE products (
  product_id VARCHAR(20) PRIMARY KEY,
  product_name VARCHAR(120) NOT NULL,
  category_id INT NOT NULL,
  audience ENUM('Men','Women','Unisex') NOT NULL DEFAULT 'Unisex',
  finish VARCHAR(80),
  price DECIMAL(10,2) NOT NULL,
  currency CHAR(3) NOT NULL DEFAULT 'INR',
  description TEXT NOT NULL,
  image_url VARCHAR(500),
  is_available BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES categories(category_id),
  CONSTRAINT chk_product_price CHECK (price >= 0),
  INDEX idx_product_price (price),
  INDEX idx_product_audience (audience),
  INDEX idx_product_available (is_available)
);

-- Bridge tables allow one product to match multiple materials/outfits/types.
CREATE TABLE product_materials (
  product_id VARCHAR(20) NOT NULL,
  material_id INT NOT NULL,
  PRIMARY KEY (product_id, material_id),
  FOREIGN KEY (product_id) REFERENCES products(product_id) ON DELETE CASCADE,
  FOREIGN KEY (material_id) REFERENCES materials(material_id)
);

CREATE TABLE product_outfits (
  product_id VARCHAR(20) NOT NULL,
  outfit_id INT NOT NULL,
  PRIMARY KEY (product_id, outfit_id),
  FOREIGN KEY (product_id) REFERENCES products(product_id) ON DELETE CASCADE,
  FOREIGN KEY (outfit_id) REFERENCES outfits(outfit_id)
);

CREATE TABLE product_usage_types (
  product_id VARCHAR(20) NOT NULL,
  usage_type_id INT NOT NULL,
  PRIMARY KEY (product_id, usage_type_id),
  FOREIGN KEY (product_id) REFERENCES products(product_id) ON DELETE CASCADE,
  FOREIGN KEY (usage_type_id) REFERENCES usage_types(usage_type_id)
);

INSERT INTO categories(category_name) VALUES
('Rings'),('Bands'),('Necklaces'),('Earrings'),('Bracelets'),('Chains'),('Pendants');
INSERT INTO materials(material_name) VALUES
('Gold'),('Silver'),('Platinum'),('Pearl'),('Diamond/Stones');
INSERT INTO outfits(outfit_name) VALUES
('Casual (Jeans & Top)'),('Ethnic Wear'),('Party Wear (Western)');
INSERT INTO usage_types(type_name) VALUES
('Daily Wear'),('Professional/Work'),('Traditional/Festive'),('Partywear');

INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-001','Shamsi Diamond Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','Yellow Gold',11740,'A delicate gold ring with a small diamond accent and a refined everyday profile.','/assets/products/rings-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-002','Rosebud Ruby Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','Yellow Gold',28425,'A ruby-coloured centre stone framed by a warm gold setting.','/assets/products/rings-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-002',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-003','Felicity Diamond Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','Yellow Gold',36795,'A polished gold ring with a bright diamond arrangement for special occasions.','/assets/products/rings-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-003',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-004','Classic Hallmark Gold Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Unisex','Yellow Gold',40361,'A simple 18K-style gold band with a clean, understated finish.','/assets/products/rings-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-004',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-005','Vanki Silver Zircon Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','925 Silver',1699,'A graceful silver ring with a subtle zircon detail inspired by traditional curves.','/assets/products/rings-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-005',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-006','Minimal Silver Stone Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Unisex','925 Silver',1501,'A slim silver ring with a small stone accent for easy everyday styling.','/assets/products/rings-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-006',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-007','Love Island Silver Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','925 Silver',1274,'A delicate silver ring with a small sparkling zircon detail.','/assets/products/rings-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-007',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-008','Open Leaf Silver Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','925 Silver',1104,'An open-ended silver ring with a leaf-inspired shape.','/assets/products/rings-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-008',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-009','Ancy Platinum Solitaire Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','Platinum',35593,'A classic platinum solitaire-inspired ring with a clean, elegant setting.','/assets/products/rings-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-009',(SELECT material_id FROM materials WHERE material_name='Platinum'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('RIN-010','Rose Gold Droplet Ring',(SELECT category_id FROM categories WHERE category_name='Rings'),'Women','Rose Gold',29964,'A warm rose-gold ring with a soft droplet silhouette.','/assets/products/rings-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('RIN-010',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('RIN-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('RIN-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-001','Classic Gold Comfort Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Unisex','Yellow Gold',8999,'A smooth rounded band designed for simple, comfortable everyday wear.','/assets/products/bands-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-002','Slim Gold Stack Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Women','Yellow Gold',6499,'A fine gold band that pairs easily with other rings.','/assets/products/bands-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-002',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-003','Rose Gold Minimal Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Unisex','Rose Gold',7499,'A minimal rose-gold band with a soft polished finish.','/assets/products/bands-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-003',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-004','Textured Gold Couple Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Unisex','Yellow Gold',10999,'A lightly textured gold band with a timeless profile.','/assets/products/bands-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-004',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-005','Classic Silver Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Unisex','925 Silver',1299,'A plain silver band with a neat, low-profile shape.','/assets/products/bands-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-005',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-006','Matte Silver Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Men','Matte Silver',1599,'A brushed silver-look band with a contemporary matte surface.','/assets/products/bands-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-006',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-007','Silver Twist Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Women','925 Silver',1799,'A slim twisted silver band with a subtle statement look.','/assets/products/bands-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-007',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-008','Platinum-look Slim Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Unisex','Platinum',8999,'A clean platinum band design with a smooth, understated finish.','/assets/products/bands-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-008',(SELECT material_id FROM materials WHERE material_name='Platinum'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-009','Platinum Edge Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Men','Platinum',12999,'A slightly wider band with fine edge detailing.','/assets/products/bands-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-009',(SELECT material_id FROM materials WHERE material_name='Platinum'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BAN-010','Rose Gold Bead-edge Band',(SELECT category_id FROM categories WHERE category_name='Bands'),'Women','Rose Gold',7999,'A rose-gold band finished with delicate beaded edges.','/assets/products/bands-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BAN-010',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BAN-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BAN-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-001','Golden Halo Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Yellow Gold',2499,'A fine gold-tone necklace with a small halo-style centre detail.','/assets/products/necklaces-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-002','Golden Heart Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Yellow Gold',1899,'A simple heart pendant on a delicate chain.','/assets/products/necklaces-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-002',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-003','Golden Leaf Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Yellow Gold',2199,'A nature-inspired leaf motif on a lightweight chain.','/assets/products/necklaces-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-003',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-004','Antique Temple Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Antique Gold',4999,'A traditional temple-inspired necklace with detailed motifs.','/assets/products/necklaces-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-004',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-005','Royal Kundan Choker',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Gold-tone Kundan',5999,'A close-fitting festive choker with kundan-style stone detailing.','/assets/products/necklaces-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-005',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-006','Silver Moon Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Unisex','925 Silver',1499,'A small crescent-moon pendant on a fine silver chain.','/assets/products/necklaces-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-006',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-007','Silver Butterfly Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','925 Silver',1299,'A delicate butterfly motif with a bright silver finish.','/assets/products/necklaces-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-007',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-008','Silver Bar Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Unisex','925 Silver',1199,'A minimal horizontal bar pendant for understated styling.','/assets/products/necklaces-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-008',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-009','Platinum Infinity Necklace',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Platinum',7999,'An infinity-inspired pendant with a refined platinum-look chain.','/assets/products/necklaces-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-009',(SELECT material_id FROM materials WHERE material_name='Platinum'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('NEC-010','Pearl Statement Choker',(SELECT category_id FROM categories WHERE category_name='Necklaces'),'Women','Freshwater Pearl',3499,'A pearl-focused statement choker for dressy occasions.','/assets/products/necklaces-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('NEC-010',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('NEC-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('NEC-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-001','Classic Gold Hoops',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Yellow Gold',1799,'Medium-sized gold hoops with a clean rounded profile.','/assets/products/earrings-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-002','Golden Mini Studs',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Unisex','Yellow Gold',999,'Small gold studs designed for subtle everyday styling.','/assets/products/earrings-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-002',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-003','Gold Geometric Drops',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Yellow Gold',2299,'Modern geometric drop earrings with a polished gold finish.','/assets/products/earrings-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-003',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-004','Royal Gold Jhumkas',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Antique Gold',3299,'Traditional jhumka-inspired earrings with detailed hanging elements.','/assets/products/earrings-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-004',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-005','Golden Crystal Chandeliers',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Gold-tone with crystals',3999,'Statement chandelier earrings with sparkling crystal accents.','/assets/products/earrings-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-005',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-006','Silver Mini Hoops',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Unisex','925 Silver',899,'Lightweight small silver hoops for everyday use.','/assets/products/earrings-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-006',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-007','Silver Star Studs',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','925 Silver',799,'Tiny star-shaped silver studs with a simple polished finish.','/assets/products/earrings-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-007',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-008','Oxidised Silver Jhumkas',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Oxidised Silver',1599,'Oxidised-look jhumkas with a traditional silhouette.','/assets/products/earrings-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-008',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-009','Classic Pearl Studs',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Women','Freshwater Pearl',1499,'Simple pearl studs that work with both office and occasion outfits.','/assets/products/earrings-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-009',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('EAR-010','Diamond-look Solitaire Studs',(SELECT category_id FROM categories WHERE category_name='Earrings'),'Unisex','Clear Crystal',1999,'Solitaire-inspired studs with a bright clear stone appearance.','/assets/products/earrings-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('EAR-010',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('EAR-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('EAR-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-001','Slim Gold Chain Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Yellow Gold',699,'A fine chain bracelet with a delicate gold-tone finish.','/assets/products/bracelets-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-002','Dainty Silver Cuff',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Unisex','925 Silver',599,'A slim open cuff with a clean silver finish.','/assets/products/bracelets-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-002',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-003','Pearl Bead Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Freshwater Pearl',799,'A strand of small pearls for a soft traditional look.','/assets/products/bracelets-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-003',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-004','Crystal Tennis Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Clear Crystal',1299,'A line of sparkling crystal accents in a tennis-style setting.','/assets/products/bracelets-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-004',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-005','Gold Link Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Unisex','Yellow Gold',999,'A simple linked bracelet with a polished gold-tone finish.','/assets/products/bracelets-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-005',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-006','Emerald Accent Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Green Stone',1199,'A bracelet with green stone accents for festive styling.','/assets/products/bracelets-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-006',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-007','Sculptural Gold Cuff',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Yellow Gold',1499,'A bold sculptural cuff with a smooth gold-tone surface.','/assets/products/bracelets-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-007',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-008','Crystal Layered Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Clear Crystal',1399,'A layered bracelet look with small crystal accents.','/assets/products/bracelets-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-008',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-009','Pearl Cluster Bracelet',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Women','Freshwater Pearl',1699,'A clustered pearl design with a decorative, occasion-ready look.','/assets/products/bracelets-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-009',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('BRA-010','Chunky Gold Statement Cuff',(SELECT category_id FROM categories WHERE category_name='Bracelets'),'Unisex','Yellow Gold',1899,'A wider statement cuff with a bold polished gold-tone finish.','/assets/products/bracelets-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('BRA-010',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('BRA-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('BRA-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-001','Golden Classic Cable Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',2499,'A classic cable-link chain with evenly spaced oval links.','/assets/products/chains-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-002','Golden Figaro Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',2999,'A Figaro pattern alternating short and longer links.','/assets/products/chains-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-002',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-003','Golden Rope Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',3499,'A twisted rope-style chain with a textured reflective surface.','/assets/products/chains-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-003',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-004','Golden Box Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',2799,'A neat box-link chain with a clean geometric appearance.','/assets/products/chains-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-004',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-005','Golden Snake Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',3299,'A smooth flexible chain with closely connected links.','/assets/products/chains-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-005',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-006','Golden Singapore Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Women','Yellow Gold',2699,'A delicate twisted Singapore-style chain with subtle sparkle.','/assets/products/chains-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-006',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-007','Golden Herringbone Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',3999,'A flat herringbone chain with a sleek flowing profile.','/assets/products/chains-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-007',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-008','Golden Bead Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Women','Yellow Gold',2899,'A fine chain with small bead-like accents along its length.','/assets/products/chains-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-008',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-009','Golden Paperclip Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Unisex','Yellow Gold',3199,'An open elongated-link chain with a contemporary look.','/assets/products/chains-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-009',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('CHA-010','Golden Curb Chain',(SELECT category_id FROM categories WHERE category_name='Chains'),'Men','Yellow Gold',3699,'A classic curb-link chain with a slightly bold profile.','/assets/products/chains-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('CHA-010',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('CHA-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('CHA-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-001','Tiny Gold Heart Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Yellow Gold',599,'A tiny heart-shaped pendant on a fine chain.','/assets/products/pendants-01.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-001',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-001',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-001',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-002','Geometric Silver Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Unisex','925 Silver',499,'A simple geometric pendant with a clean silver finish.','/assets/products/pendants-02.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-002',(SELECT material_id FROM materials WHERE material_name='Silver'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-002',(SELECT outfit_id FROM outfits WHERE outfit_name='Professional/Work'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-002',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-003','Pearl Drop Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Freshwater Pearl',799,'A single pearl drop suspended from a delicate setting.','/assets/products/pendants-03.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-003',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-003',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-003',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-004','Solitaire Crystal Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Clear Crystal',999,'A solitaire-inspired clear stone pendant.','/assets/products/pendants-04.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-004',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-004',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-004',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-005','Gold Initial Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Unisex','Yellow Gold',699,'A minimal initial-style pendant with a gold-tone finish.','/assets/products/pendants-05.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-005',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-005',(SELECT outfit_id FROM outfits WHERE outfit_name='Casual (Jeans & Top)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-005',(SELECT usage_type_id FROM usage_types WHERE type_name='Daily Wear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-006','Emerald Statement Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Green Stone',1199,'A green-stone centre pendant for traditional outfits.','/assets/products/pendants-06.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-006',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-006',(SELECT outfit_id FROM outfits WHERE outfit_name='Ethnic Wear'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-006',(SELECT usage_type_id FROM usage_types WHERE type_name='Traditional/Festive'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-007','Sculptural Gold Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Unisex','Yellow Gold',1499,'An abstract sculptural pendant with a bold polished surface.','/assets/products/pendants-07.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-007',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-007',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-007',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-008','Oversized Pearl Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Freshwater Pearl',1599,'A larger pearl focal piece for statement styling.','/assets/products/pendants-08.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-008',(SELECT material_id FROM materials WHERE material_name='Pearl'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-008',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-008',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-009','Geometric Stone Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Unisex','Multicolour Stone',1699,'A geometric pendant with a colourful stone accent.','/assets/products/pendants-09.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-009',(SELECT material_id FROM materials WHERE material_name='Diamond/Stones'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-009',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-009',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));
INSERT INTO products(product_id,product_name,category_id,audience,finish,price,description,image_url) VALUES ('PEN-010','Layered Statement Pendant',(SELECT category_id FROM categories WHERE category_name='Pendants'),'Women','Yellow Gold',1899,'A layered pendant design with a contemporary gold-tone look.','/assets/products/pendants-10.jpg');
INSERT INTO product_materials(product_id,material_id) VALUES ('PEN-010',(SELECT material_id FROM materials WHERE material_name='Gold'));
INSERT INTO product_outfits(product_id,outfit_id) VALUES ('PEN-010',(SELECT outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)'));
INSERT INTO product_usage_types(product_id,usage_type_id) VALUES ('PEN-010',(SELECT usage_type_id FROM usage_types WHERE type_name='Partywear'));

-- Example: add another valid compatibility without changing the product row.
-- INSERT INTO product_outfits(product_id,outfit_id)
-- SELECT 'RIN-001', outfit_id FROM outfits WHERE outfit_name='Party Wear (Western)';

-- Catalogue count check: should return 10 for every category.
SELECT c.category_name, COUNT(p.product_id) AS product_count
FROM categories c LEFT JOIN products p ON p.category_id=c.category_id
GROUP BY c.category_id,c.category_name ORDER BY c.category_id;

-- API query pattern: every preference is optional. Build predicates only
-- for preferences actually supplied; use IN (...) for multi-select filters.
-- Example (single selected material/outfit/type):
-- SELECT DISTINCT p.* FROM products p
-- JOIN categories c ON c.category_id=p.category_id
-- JOIN product_materials pm ON pm.product_id=p.product_id
-- JOIN materials m ON m.material_id=pm.material_id
-- JOIN product_outfits po ON po.product_id=p.product_id
-- JOIN outfits o ON o.outfit_id=po.outfit_id
-- JOIN product_usage_types put ON put.product_id=p.product_id
-- JOIN usage_types t ON t.usage_type_id=put.usage_type_id
-- WHERE p.is_available=TRUE
--   AND (:category IS NULL OR c.category_name=:category)
--   AND (:audience IS NULL OR p.audience=:audience OR p.audience='Unisex')
--   AND (:maxBudget IS NULL OR p.price<=:maxBudget)
--   AND (:material IS NULL OR m.material_name=:material)
--   AND (:outfit IS NULL OR o.outfit_name=:outfit)
--   AND (:type IS NULL OR t.type_name=:type);

-- Add a second searchable material tag when a gold/silver base also has an explicit stone detail.
-- This lets users find a gold-and-diamond piece under either Gold or Diamond/Stones.
INSERT IGNORE INTO product_materials(product_id, material_id)
SELECT p.product_id, m.material_id
FROM products p
JOIN materials m ON m.material_name='Diamond/Stones'
WHERE LOWER(CONCAT(p.product_name, ' ', p.description)) REGEXP 'diamond|ruby|sapphire|emerald|zircon|kundan|stone|crystal';
