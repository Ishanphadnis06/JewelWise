DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS order_status_history;
DROP TABLE IF EXISTS user_sessions;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS order_items;
DROP TABLE IF EXISTS orders;
DROP TABLE IF EXISTS cart_items;
DROP TABLE IF EXISTS carts;
DROP TABLE IF EXISTS product_usage_types;
DROP TABLE IF EXISTS product_outfits;
DROP TABLE IF EXISTS product_materials;
DROP TABLE IF EXISTS usage_types;
DROP TABLE IF EXISTS outfits;
DROP TABLE IF EXISTS materials;
DROP TABLE IF EXISTS products;
DROP TABLE IF EXISTS categories;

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
  audience VARCHAR(20) NOT NULL DEFAULT 'Unisex',
  finish VARCHAR(80),
  colour VARCHAR(160),
  purity_karatage VARCHAR(200),
  is_gold BOOLEAN NOT NULL DEFAULT FALSE,
  price DECIMAL(10,2) NOT NULL,
  currency CHAR(3) NOT NULL DEFAULT 'INR',
  description TEXT NOT NULL,
  design_details TEXT,
  dimensions VARCHAR(255),
  weight VARCHAR(80),
  style_characteristics VARCHAR(255),
  care_instructions TEXT,
  collection_tag VARCHAR(32) NOT NULL DEFAULT 'BEST_SELLER',
  illustrative_specification BOOLEAN NOT NULL DEFAULT TRUE,
  image_url VARCHAR(500),
  is_available BOOLEAN NOT NULL DEFAULT TRUE,
  stock_quantity INT NOT NULL DEFAULT 25,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES categories(category_id)
);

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
