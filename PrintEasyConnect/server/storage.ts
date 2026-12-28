import { drizzle } from "drizzle-orm/neon-serverless";
import { Pool, neonConfig } from "@neondatabase/serverless";
import { eq, and, desc, sql } from "drizzle-orm";
import ws from "ws";

neonConfig.webSocketConstructor = ws;
import {
  users,
  shops,
  orders,
  orderItems,
  chatMessages,
  reviews,
  type User,
  type InsertUser,
  type Shop,
  type InsertShop,
  type Order,
  type InsertOrder,
  type OrderItem,
  type InsertOrderItem,
  type ChatMessage,
  type InsertChatMessage,
  type Review,
  type InsertReview,
} from "@shared/schema";

const pool = new Pool({ connectionString: process.env.DATABASE_URL });
export const db = drizzle({ client: pool });

export interface IStorage {
  // Users
  getUser(id: string): Promise<User | undefined>;
  getUserByUsername(username: string): Promise<User | undefined>;
  createUser(user: InsertUser): Promise<User>;

  // Shops
  getShops(): Promise<Shop[]>;
  getShop(id: string): Promise<Shop | undefined>;
  getShopsByLocation(lat: number, lng: number, radiusKm: number): Promise<Shop[]>;
  createShop(shop: InsertShop): Promise<Shop>;
  updateShop(id: string, shop: Partial<InsertShop>): Promise<Shop | undefined>;

  // Orders
  getOrders(userId: string, userRole: string): Promise<Order[]>;
  getOrder(id: string): Promise<Order | undefined>;
  createOrder(order: InsertOrder): Promise<Order>;
  updateOrder(id: string, order: Partial<InsertOrder>): Promise<Order | undefined>;
  updateOrderStatus(id: string, status: string): Promise<Order | undefined>;
  generatePickupCode(orderId: string): Promise<string>;

  // Order Items
  getOrderItems(orderId: string): Promise<OrderItem[]>;
  createOrderItem(item: InsertOrderItem): Promise<OrderItem>;

  // Chat Messages
  getChatMessages(orderId: string): Promise<ChatMessage[]>;
  createChatMessage(message: InsertChatMessage): Promise<ChatMessage>;

  // Reviews
  getReviews(shopId: string): Promise<Review[]>;
  createReview(review: InsertReview): Promise<Review>;
  updateShopRating(shopId: string): Promise<void>;
}

export class DatabaseStorage implements IStorage {
  // Users
  async getUser(id: string): Promise<User | undefined> {
    const result = await db.select().from(users).where(eq(users.id, id));
    return result[0];
  }

  async getUserByUsername(username: string): Promise<User | undefined> {
    const result = await db.select().from(users).where(eq(users.username, username));
    return result[0];
  }

  async createUser(insertUser: InsertUser): Promise<User> {
    const result = await db.insert(users).values(insertUser).returning();
    return result[0];
  }

  // Shops
  async getShops(): Promise<Shop[]> {
    return await db.select().from(shops).orderBy(desc(shops.rating));
  }

  async getShop(id: string): Promise<Shop | undefined> {
    const result = await db.select().from(shops).where(eq(shops.id, id));
    return result[0];
  }

  async getShopsByLocation(lat: number, lng: number, radiusKm: number): Promise<Shop[]> {
    // Simple implementation - in production you'd use PostGIS
    return await this.getShops();
  }

  async createShop(shop: InsertShop): Promise<Shop> {
    const result = await db.insert(shops).values(shop).returning();
    return result[0];
  }

  async updateShop(id: string, shop: Partial<InsertShop>): Promise<Shop | undefined> {
    const result = await db
      .update(shops)
      .set(shop)
      .where(eq(shops.id, id))
      .returning();
    return result[0];
  }

  // Orders
  async getOrders(userId: string, userRole: string): Promise<Order[]> {
    if (userRole === "customer") {
      return await db
        .select()
        .from(orders)
        .where(eq(orders.customerId, userId))
        .orderBy(desc(orders.createdAt));
    } else {
      // Get orders for shops owned by this user
      const userShops = await db.select().from(shops).where(eq(shops.ownerId, userId));
      if (userShops.length === 0) return [];
      
      const shopIds = userShops.map(s => s.id);
      return await db
        .select()
        .from(orders)
        .where(sql`${orders.shopId} = ANY(${shopIds})`)
        .orderBy(desc(orders.createdAt));
    }
  }

  async getOrder(id: string): Promise<Order | undefined> {
    const result = await db.select().from(orders).where(eq(orders.id, id));
    return result[0];
  }

  async createOrder(order: InsertOrder): Promise<Order> {
    const result = await db.insert(orders).values(order).returning();
    return result[0];
  }

  async updateOrder(id: string, order: Partial<InsertOrder>): Promise<Order | undefined> {
    const result = await db
      .update(orders)
      .set({ ...order, updatedAt: new Date() })
      .where(eq(orders.id, id))
      .returning();
    return result[0];
  }

  async updateOrderStatus(id: string, status: string): Promise<Order | undefined> {
    const result = await db
      .update(orders)
      .set({ status, updatedAt: new Date() })
      .where(eq(orders.id, id))
      .returning();
    return result[0];
  }

  async generatePickupCode(orderId: string): Promise<string> {
    const code = Math.floor(1000 + Math.random() * 9000).toString();
    await db
      .update(orders)
      .set({ pickupCode: code, updatedAt: new Date() })
      .where(eq(orders.id, orderId));
    return code;
  }

  // Order Items
  async getOrderItems(orderId: string): Promise<OrderItem[]> {
    return await db.select().from(orderItems).where(eq(orderItems.orderId, orderId));
  }

  async createOrderItem(item: InsertOrderItem): Promise<OrderItem> {
    const result = await db.insert(orderItems).values(item).returning();
    return result[0];
  }

  // Chat Messages
  async getChatMessages(orderId: string): Promise<ChatMessage[]> {
    return await db
      .select()
      .from(chatMessages)
      .where(eq(chatMessages.orderId, orderId))
      .orderBy(chatMessages.createdAt);
  }

  async createChatMessage(message: InsertChatMessage): Promise<ChatMessage> {
    const result = await db.insert(chatMessages).values(message).returning();
    return result[0];
  }

  // Reviews
  async getReviews(shopId: string): Promise<Review[]> {
    return await db
      .select()
      .from(reviews)
      .where(eq(reviews.shopId, shopId))
      .orderBy(desc(reviews.createdAt));
  }

  async createReview(review: InsertReview): Promise<Review> {
    const result = await db.insert(reviews).values(review).returning();
    
    // Update shop rating
    await this.updateShopRating(review.shopId);
    
    return result[0];
  }

  async updateShopRating(shopId: string): Promise<void> {
    const shopReviews = await this.getReviews(shopId);
    if (shopReviews.length === 0) return;
    
    const avgRating = shopReviews.reduce((sum, r) => sum + r.rating, 0) / shopReviews.length;
    await db
      .update(shops)
      .set({ rating: avgRating.toFixed(2) })
      .where(eq(shops.id, shopId));
  }
}

export const storage = new DatabaseStorage();
