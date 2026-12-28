import { sql } from "drizzle-orm";
import { pgTable, text, varchar, integer, decimal, timestamp, boolean, jsonb } from "drizzle-orm/pg-core";
import { createInsertSchema, createSelectSchema } from "drizzle-zod";
import { z } from "zod";

// Users
export const users = pgTable("users", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  username: text("username").notNull().unique(),
  password: text("password").notNull(),
  role: text("role").notNull().default("customer"), // customer | business
  fullName: text("full_name"),
  createdAt: timestamp("created_at").defaultNow(),
});

export const insertUserSchema = createInsertSchema(users).pick({
  username: true,
  password: true,
  role: true,
  fullName: true,
});

export type InsertUser = z.infer<typeof insertUserSchema>;
export type User = typeof users.$inferSelect;

// Shops
export const shops = pgTable("shops", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  ownerId: varchar("owner_id").references(() => users.id),
  name: text("name").notNull(),
  location: text("location").notNull(),
  latitude: decimal("latitude", { precision: 10, scale: 8 }),
  longitude: decimal("longitude", { precision: 11, scale: 8 }),
  priceColor: decimal("price_color", { precision: 10, scale: 2 }).notNull(),
  priceBW: decimal("price_bw", { precision: 10, scale: 2 }).notNull(),
  rating: decimal("rating", { precision: 3, scale: 2 }).default("0.00"),
  status: text("status").notNull().default("active"), // active | busy | closed
  imageUrl: text("image_url"),
  services: jsonb("services").notNull().default('{"binding": 15, "staple": 2, "lamination": 10, "hole_punch": 1}'),
  rushMultipliers: jsonb("rush_multipliers").notNull().default('{"standard": 1.0, "express": 1.5, "urgent": 2.0}'),
  deliveryBaseRate: decimal("delivery_base_rate", { precision: 10, scale: 2 }).default("20.00"),
  createdAt: timestamp("created_at").defaultNow(),
});

export const insertShopSchema = createInsertSchema(shops).omit({ id: true, createdAt: true, rating: true });
export type InsertShop = z.infer<typeof insertShopSchema>;
export type Shop = typeof shops.$inferSelect;

// Orders
export const orders = pgTable("orders", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  customerId: varchar("customer_id").notNull().references(() => users.id),
  shopId: varchar("shop_id").notNull().references(() => shops.id),
  status: text("status").notNull().default("requested"), // requested | quoted | accepted | paid_reserved | printing | printed | ready_for_pickup | out_for_delivery | completed | disputed | cancelled
  
  // Pricing
  costPrinting: decimal("cost_printing", { precision: 10, scale: 2 }).notNull(),
  costFinishing: decimal("cost_finishing", { precision: 10, scale: 2 }).default("0.00"),
  costDelivery: decimal("cost_delivery", { precision: 10, scale: 2 }).default("0.00"),
  rushMultiplier: decimal("rush_multiplier", { precision: 3, scale: 2 }).default("1.00"),
  platformFee: decimal("platform_fee", { precision: 10, scale: 2 }).default("0.00"),
  total: decimal("total", { precision: 10, scale: 2 }).notNull(),
  
  // Quote from shop
  quotedAmount: decimal("quoted_amount", { precision: 10, scale: 2 }),
  quotedEta: text("quoted_eta"),
  quoteNote: text("quote_note"),
  
  // Collection
  deliveryMethod: text("delivery_method").notNull().default("pickup"), // pickup | delivery
  deliveryAddress: text("delivery_address"),
  pickupCode: varchar("pickup_code", { length: 4 }),
  
  // Proof
  proofImageUrl: text("proof_image_url"),
  
  // Timestamps
  createdAt: timestamp("created_at").defaultNow(),
  updatedAt: timestamp("updated_at").defaultNow(),
});

export const insertOrderSchema = createInsertSchema(orders).omit({ id: true, createdAt: true, updatedAt: true });
export type InsertOrder = z.infer<typeof insertOrderSchema>;
export type Order = typeof orders.$inferSelect;

// Order Items
export const orderItems = pgTable("order_items", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  orderId: varchar("order_id").notNull().references(() => orders.id, { onDelete: "cascade" }),
  fileName: text("file_name").notNull(),
  fileUrl: text("file_url"),
  totalPages: integer("total_pages").notNull(),
  colorPages: integer("color_pages").notNull().default(0),
  bwPages: integer("bw_pages").notNull().default(0),
  copies: integer("copies").notNull().default(1),
  finishing: jsonb("finishing").notNull().default('{}'), // {binding, staple, lamination, hole_punch}
});

export const insertOrderItemSchema = createInsertSchema(orderItems).omit({ id: true });
export type InsertOrderItem = z.infer<typeof insertOrderItemSchema>;
export type OrderItem = typeof orderItems.$inferSelect;

// Chat Messages
export const chatMessages = pgTable("chat_messages", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  orderId: varchar("order_id").notNull().references(() => orders.id, { onDelete: "cascade" }),
  senderId: varchar("sender_id").notNull().references(() => users.id),
  senderType: text("sender_type").notNull(), // customer | business
  message: text("message").notNull(),
  createdAt: timestamp("created_at").defaultNow(),
});

export const insertChatMessageSchema = createInsertSchema(chatMessages).omit({ id: true, createdAt: true });
export type InsertChatMessage = z.infer<typeof insertChatMessageSchema>;
export type ChatMessage = typeof chatMessages.$inferSelect;

// Reviews
export const reviews = pgTable("reviews", {
  id: varchar("id").primaryKey().default(sql`gen_random_uuid()`),
  orderId: varchar("order_id").notNull().references(() => orders.id),
  shopId: varchar("shop_id").notNull().references(() => shops.id),
  customerId: varchar("customer_id").notNull().references(() => users.id),
  rating: integer("rating").notNull(), // 1-5
  comment: text("comment"),
  createdAt: timestamp("created_at").defaultNow(),
});

export const insertReviewSchema = createInsertSchema(reviews).omit({ id: true, createdAt: true });
export type InsertReview = z.infer<typeof insertReviewSchema>;
export type Review = typeof reviews.$inferSelect;
