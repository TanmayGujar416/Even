package com.even.tracker.ui.components

import androidx.annotation.DrawableRes
import com.even.tracker.R

@DrawableRes
fun categoryIconRes(categoryName: String): Int = when (categoryName.trim().lowercase()) {
    "food" -> R.drawable.ic_cat_food
    "travel" -> R.drawable.ic_cat_travel
    "kirana" -> R.drawable.ic_cat_kirana
    "recharge" -> R.drawable.ic_cat_recharge
    "bills" -> R.drawable.ic_cat_bills
    "entertainment" -> R.drawable.ic_cat_entertainment
    "rent" -> R.drawable.ic_cat_rent
    "income" -> R.drawable.ic_cat_income
    "transfer" -> R.drawable.ic_cat_transfer
    else -> R.drawable.ic_cat_other
}
