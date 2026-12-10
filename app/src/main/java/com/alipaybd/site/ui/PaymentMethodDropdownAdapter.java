package com.alipaybd.site.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Filter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.alipaybd.site.R;
import com.alipaybd.site.util.PaymentMethods;

import java.util.List;

/**
 * Dropdown adapter for payment methods grouped by Mobile Banking / Banks / Bangla QR / Other.
 */
public final class PaymentMethodDropdownAdapter extends ArrayAdapter<PaymentMethods.MethodInfo> {

    private final List<PaymentMethods.MethodInfo> items;

    public PaymentMethodDropdownAdapter(@NonNull Context context, @NonNull List<PaymentMethods.MethodInfo> items) {
        super(context, 0, items);
        this.items = items;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Nullable
    @Override
    public PaymentMethods.MethodInfo getItem(int position) {
        return items.get(position);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(getContext()).inflate(R.layout.item_payment_method_dropdown, parent, false);
        }

        PaymentMethods.MethodInfo item = items.get(position);
        TextView tvHeader = view.findViewById(R.id.tvCategoryHeader);
        View dot = view.findViewById(R.id.viewMethodDot);
        TextView tvName = view.findViewById(R.id.tvMethodName);
        TextView tvAddress = view.findViewById(R.id.tvMethodAddress);

        boolean showHeader = position == 0 || !items.get(position - 1).category.equals(item.category);
        if (showHeader) {
            tvHeader.setVisibility(View.VISIBLE);
            tvHeader.setText(item.category);
        } else {
            tvHeader.setVisibility(View.GONE);
        }

        ViewCompat.setBackgroundTintList(dot, ColorStateList.valueOf(item.color));
        tvName.setText(item.label);
        tvAddress.setText(item.address.isEmpty() ? "Custom" : item.address);

        return view;
    }

    @NonNull
    @Override
    public Filter getFilter() {
        return new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence constraint) {
                FilterResults results = new FilterResults();
                results.values = items;
                results.count = items.size();
                return results;
            }

            @Override
            protected void publishResults(CharSequence constraint, FilterResults results) {
                notifyDataSetChanged();
            }

            @Override
            public CharSequence convertResultToString(Object resultValue) {
                if (resultValue instanceof PaymentMethods.MethodInfo) {
                    return ((PaymentMethods.MethodInfo) resultValue).label;
                }
                return super.convertResultToString(resultValue);
            }
        };
    }
}
